#!/usr/bin/env bash
# Gestion des tâches du projet sur GitHub (gh, Projects v2) ou GitLab (glab, labels à portée).
# Configuration : .agents/project.conf (forge, dépôt, branche d'intégration, listes de valeurs).
#
#   task.sh new "<titre>" <Priorité> <Catégorie> <Domaine> [fichier-corps|-] [label...]
#   task.sh set <n> <champ> <valeur>          # Status, Priorité, Catégorie, Domaine, Échéance (AAAA-MM-JJ)
#   task.sh status <n> <statut>               # raccourci pour set <n> Status <statut>
#   task.sh show <n>                          # labels, assignés et champs (issue ; GitLab : !<n> pour une MR)
#   task.sh pr <pr|mr> <issue>                # PR/MR : champs, labels, assigné et statut « en revue » copiés de l'issue
#   task.sh report <n> <fichier>              # poste le fichier en commentaire, label « rapport d'agent » (refusé s'il cite un chemin local)
#   task.sh sync-labels --all-open | <n>...   # remet les labels en phase (GitHub : d'après les champs ; GitLab : contrôle)
#   task.sh setup                             # crée les labels manquants (et, sur GitHub, les champs du projet) ; idempotent
#
# Sur GitLab, une MR se désigne par !<n> (les numéros d'issues et de MR sont distincts) ; sur GitHub, # et ! sont ignorés.
# Un corps d'issue, une description de PR/MR ou un rapport ne cite jamais un chemin de la machine de l'humain
# (skill project-tasks, règle 13) : `new` et `report` le refusent, `pr` l'avertit.
# Compatible bash 3.2 (macOS) : pas de tableau associatif. Dépend de jq et de gh ou glab.
set -euo pipefail

usage() { sed -n '4,17p' "$0"; exit 2; }
die() { echo "$*" >&2; exit 2; }

# ---------------------------------------------------------------------------------------------------------------
# Configuration

STATUSES=() PRIORITIES=() CATEGORIES=() DOMAINS=()
FORGE="" REPO="" GITLAB_HOST="" BASE_BRANCH="" GH_PROJECT_OWNER="" GH_PROJECT_NUMBER="" DEFAULT_ASSIGNEE=""

load_conf() {
  local root conf v
  root=$(git rev-parse --show-toplevel 2>/dev/null) || die "hors d'un dépôt git : lancer depuis le dépôt du projet"
  conf=${TASK_CONF:-$root/.agents/project.conf}
  [[ -r $conf ]] || die "configuration introuvable : $conf (modèle : .agents/project.conf)"
  # shellcheck disable=SC1090
  . "$conf"
  case $FORGE in github|gitlab) ;; *) die "$conf : FORGE doit valoir github ou gitlab (valeur : '$FORGE')" ;; esac
  for v in REPO BASE_BRANCH; do [[ -n ${!v} ]] || die "$conf : $v est vide"; done
  if [[ $FORGE == github ]]; then
    for v in GH_PROJECT_OWNER GH_PROJECT_NUMBER; do [[ -n ${!v} ]] || die "$conf : $v est vide (forge github)"; done
  else
    [[ -n $GITLAB_HOST ]] || die "$conf : GITLAB_HOST est vide (forge gitlab)"
  fi
  [[ ${#STATUSES[@]} -eq 4 ]] || die "$conf : STATUSES doit avoir 4 valeurs, dans l'ordre : à faire, en cours, en revue, terminé"
  for v in PRIORITIES CATEGORIES DOMAINS; do
    [[ $(eval "echo \${#${v}[@]}") -gt 0 ]] || die "$conf : $v est vide"
  done
}

# valeurs permises d'un champ, une par ligne
values_of() {
  case $1 in
    Status) printf '%s\n' "${STATUSES[@]}" ;;
    Priorité) printf '%s\n' "${PRIORITIES[@]}" ;;
    Catégorie) printf '%s\n' "${CATEGORIES[@]}" ;;
    Domaine) printf '%s\n' "${DOMAINS[@]}" ;;
    *) return 1 ;;
  esac
}

# check_value <champ> <valeur> : sortie 2 si la valeur n'est pas dans les listes de la configuration
check_value() {
  local f=$1 v=$2
  case $f in
    Échéance) [[ $v =~ ^[0-9]{4}-[0-9]{2}-[0-9]{2}$ ]] || die "Échéance : format AAAA-MM-JJ attendu (reçu : $v)"; return 0 ;;
  esac
  values_of "$f" >/dev/null 2>&1 || die "champ inconnu : $f (champs : Status, Priorité, Catégorie, Domaine, Échéance)"
  values_of "$f" | grep -qxF -- "$v" && return 0
  die "valeur inconnue pour $f : $v (valeurs : $(values_of "$f" | paste -sd, - | sed 's/,/, /g'))"
}

TODO_STATUS() { echo "${STATUSES[0]}"; }
REVIEW_STATUS() { echo "${STATUSES[2]}"; }
DONE_STATUS() { echo "${STATUSES[3]}"; }

# parse_ref <réf> : REF_KIND (issue|mr) et REF_N ; « !12 » désigne une MR sur GitLab
parse_ref() {
  local r=$1
  REF_KIND=issue
  if [[ $r == '!'* ]]; then r=${r#!}; [[ $FORGE == gitlab ]] && REF_KIND=mr; fi
  r=${r#\#}
  [[ $r =~ ^[0-9]+$ ]] || die "numéro attendu : $1"
  REF_N=$r
}

# ---------------------------------------------------------------------------------------------------------------
# Chemins locaux (répertoire personnel, /tmp, scratchpad d'agent, worktree) : illisibles pour les autres agents.
# Les crochets évitent que le motif ne cite lui-même un chemin local.
LOCAL_PATH_RE='(/home/|/[U]sers/|/tmp/|/private/(var|tmp)/|~/|scratchpad/|claude-tmp|/orca/workspaces/|/worktrees?/|\.worktrees/)'

# local_paths : lit stdin, imprime « ligne:texte » de chaque ligne qui cite un chemin local (sortie 1 s'il n'y en a pas)
local_paths() { grep -nE -- "$LOCAL_PATH_RE" | cut -c1-200; }

# refuse_chemins_locaux <fichier> <nom> : sortie 2, avec les lignes en cause, si le fichier cite un chemin local
refuse_chemins_locaux() {
  local hits
  hits=$(local_paths <"$1") || true
  [[ -z $hits ]] && return 0
  {
    echo "$2 refusé : il cite un chemin local, illisible pour les autres agents. Lignes en cause :"
    echo "$hits"
    echo "Inclure le contenu dans le texte, ou ranger le document dans le dépôt (docs/) par une PR/MR et citer son chemin dans le dépôt."
  } >&2
  exit 2
}

# warn_pr_body <n> <issue> <corps> : avertit (sans réécrire) si « Closes #issue » manque ou si un chemin local est cité
warn_pr_body() {
  local n=$1 iss=$2 body=$3 hits
  if ! grep -qiE "(close[sd]?|fix(e[sd])?|resolve[sd]?):? +#$iss([^0-9]|$)" <<<"$body"; then
    echo "ATTENTION : la description de #$n ne contient pas « Closes #$iss » : l'ajouter (la fusion ferme alors l'issue)." >&2
  fi
  if hits=$(local_paths <<<"$body"); then
    echo "ATTENTION : la description de #$n cite un chemin local, illisible pour les autres agents (project-tasks, règle 13) :" >&2
    echo "$hits" >&2
  fi
}

# read_body <fichier|-|vide> : définit BODYFILE (stdin copié dans un fichier temporaire pour « - »), contrôlé avant tout appel à la forge
read_body() {
  BODYFILE=${1:-}
  if [[ $BODYFILE == - ]]; then
    BODYFILE=$(mktemp); trap 'rm -f "$BODYFILE"' EXIT; cat >"$BODYFILE"
  fi
  [[ -z $BODYFILE || -r $BODYFILE ]] || die "corps illisible : $BODYFILE"
  [[ -z $BODYFILE ]] || refuse_chemins_locaux "$BODYFILE" "corps d'issue"
  return 0
}

urlenc() { jq -rn --arg p "$1" '$p|@uri'; }

# Labels fixes du dépôt : nom|couleur|description
FIXED_LABELS=(
  "agent|5319e7|Tâche réalisée par un agent IA"
  "rapport d'agent|c5def5|Porte en commentaire le rapport d'une tâche d'agent"
  "bloqué|b60205|Blocage hors du dépôt, décrit en commentaire"
  "décision requise|fbca04|Question posée dans le ticket, en attente de réponse"
)

# ===============================================================================================================
# GITHUB
# ===============================================================================================================

gh_project_id() { gh project view "$GH_PROJECT_NUMBER" --owner "$GH_PROJECT_OWNER" --format json | jq -r .id; }
gh_fields_json() { gh project field-list "$GH_PROJECT_NUMBER" --owner "$GH_PROJECT_OWNER" --format json; }

# gh_meta <n> : JSON d'une issue ou d'une PR : kind, title, state, labels, assignees, body, item (élément du projet, vide s'il n'y est pas), fields
gh_meta() {
  local sel='title state body labels(first:30){ nodes{ name } } assignees(first:10){ nodes{ login } } projectItems(first:20){ nodes{ id project{ number } fieldValues(first:30){ nodes{
        ... on ProjectV2ItemFieldSingleSelectValue{ name field{ ... on ProjectV2FieldCommon{ name } } }
        ... on ProjectV2ItemFieldTextValue{ text field{ ... on ProjectV2FieldCommon{ name } } }
        ... on ProjectV2ItemFieldDateValue{ date field{ ... on ProjectV2FieldCommon{ name } } } } } } }'
  gh api graphql -f query="query(\$o:String!,\$r:String!,\$n:Int!){ repository(owner:\$o,name:\$r){ issueOrPullRequest(number:\$n){ __typename ... on Issue{ $sel } ... on PullRequest{ $sel } } } }" \
    -f o="${REPO%/*}" -f r="${REPO#*/}" -F n="$1" |
    jq -c --argjson p "$GH_PROJECT_NUMBER" '.data.repository.issueOrPullRequest as $x
      | ([$x.projectItems.nodes[] | select(.project.number == $p)] | first) as $it
      | {kind: $x.__typename, title: $x.title, state: $x.state, body: ($x.body // ""), labels: [$x.labels.nodes[].name], assignees: [$x.assignees.nodes[].login],
         item: ($it.id // ""),
         fields: (if $it then [$it.fieldValues.nodes[] | select(.field) | {key: .field.name, value: (.name // .text // .date)}] | from_entries else {} end)}'
}

# gh_ensure_item <n> [meta-json] : identifiant de l'élément du projet, l'ajoute au projet s'il n'y est pas
gh_ensure_item() {
  local item
  item=$(jq -r .item <<<"${2:-$(gh_meta "$1")}")
  if [[ -z $item ]]; then
    item=$(gh project item-add "$GH_PROJECT_NUMBER" --owner "$GH_PROJECT_OWNER" \
      --url "$(gh api "repos/$REPO/issues/$1" | jq -r .html_url)" --format json | jq -r .id)
  fi
  echo "$item"
}

# gh_check_option <champ> <valeur> <fields-json> : sortie 2 si la valeur n'existe pas dans le projet
gh_check_option() {
  jq -e --arg n "$1" --arg v "$2" '.fields[] | select(.name==$n) | .options[] | select(.name==$v)' <<<"$3" >/dev/null && return 0
  die "valeur absente du projet pour $1 : $2 (options du projet : $(jq -r --arg n "$1" '[.fields[] | select(.name==$n) | .options[].name] | join(", ")' <<<"$3") ; lancer task.sh setup)"
}

# gh_issue_types : types d'issue du dépôt, un par ligne (vide si l'organisation n'en a pas)
gh_issue_types() {
  # shellcheck disable=SC2016 # variables GraphQL, pas shell
  gh api graphql -f query='query($o:String!,$r:String!){ repository(owner:$o,name:$r){ issueTypes(first:20){ nodes{ name } } } }' \
    -f o="${REPO%/*}" -f r="${REPO#*/}" 2>/dev/null | jq -r '.data.repository.issueTypes.nodes[]?.name' 2>/dev/null || true
}

# gh_type_for <catégorie> : type d'issue qui correspond (Bug, Feature, Task) s'il existe ; sinon rien, sans erreur
gh_type_for() {
  local want
  case $1 in Bug) want=Bug ;; Fonctionnalité) want=Feature ;; *) want=Task ;; esac
  if gh_issue_types | grep -qxF -- "$want"; then echo "$want"; fi
  return 0
}

# gh_sync_label <n> <préfixe> <valeur> [labels-courants] : ne laisse sur l'issue ou la PR que « <préfixe>: <valeur> » dans cette famille
gh_sync_label() {
  local n=$1 prefix=$2 want="$2: $3" cur=${4-} l
  [[ -n $cur || $# -ge 4 ]] || cur=$(gh api "repos/$REPO/issues/$n" | jq -r '.labels[].name')
  while IFS= read -r l; do
    if [[ $l == "$prefix: "* && $l != "$want" ]]; then
      gh api -X DELETE "repos/$REPO/issues/$n/labels/$(urlenc "$l")" >/dev/null
    fi
  done <<<"$cur"
  grep -qxF -- "$want" <<<"$cur" || gh api -X POST "repos/$REPO/issues/$n/labels" -f "labels[]=$want" >/dev/null
  return 0
}

gh_set_field() { # gh_set_field <item> <champ> <valeur> [fields-json] [project-id]
  local item=$1 name=$2 value=$3 fj=${4:-} pid=${5:-}
  [[ -n $fj ]] || fj=$(gh_fields_json)
  [[ -n $pid ]] || pid=$(gh_project_id)
  local fid type
  fid=$(jq -r --arg n "$name" '.fields[] | select(.name==$n) | .id' <<<"$fj")
  type=$(jq -r --arg n "$name" '.fields[] | select(.name==$n) | .type' <<<"$fj")
  [[ -n $fid ]] || die "champ absent du projet : $name (lancer task.sh setup)"
  case $type in
    ProjectV2SingleSelectField)
      local oid
      oid=$(jq -r --arg n "$name" --arg v "$value" '.fields[] | select(.name==$n) | .options[] | select(.name==$v) | .id' <<<"$fj")
      [[ -n $oid ]] || die "valeur absente du projet pour $name : $value (options du projet : $(jq -r --arg n "$name" '[.fields[] | select(.name==$n) | .options[].name] | join(", ")' <<<"$fj"))"
      gh project item-edit --id "$item" --project-id "$pid" --field-id "$fid" --single-select-option-id "$oid" >/dev/null ;;
    *)
      if [[ $name == "Échéance" ]]; then
        gh project item-edit --id "$item" --project-id "$pid" --field-id "$fid" --date "$value" >/dev/null
      else
        gh project item-edit --id "$item" --project-id "$pid" --field-id "$fid" --text "$value" >/dev/null
      fi ;;
  esac
}

gh_new() {
  local title=$1 prio=$2 cat=$3 dom=$4 fj pid type args url n item l assignee
  shift 4; [[ $# -gt 0 ]] && shift
  fj=$(gh_fields_json); pid=$(gh_project_id)
  # valider avant de créer : une erreur après création laisserait une issue à moitié remplie
  gh_check_option Priorité "$prio" "$fj"; gh_check_option Catégorie "$cat" "$fj"; gh_check_option Domaine "$dom" "$fj"
  type=$(gh_type_for "$cat")
  assignee=${TASK_ASSIGNEE:-${DEFAULT_ASSIGNEE:-@me}}
  args=(--repo "$REPO" --title "$title" --assignee "$assignee" --label "domaine: $dom" --label "catégorie: $cat")
  [[ -z $type ]] || args+=(--type "$type")
  if [[ -n $BODYFILE ]]; then args+=(--body-file "$BODYFILE"); else args+=(--body ""); fi
  for l in "$@"; do args+=(--label "$l"); done
  url=$(gh issue create "${args[@]}")
  n=${url##*/}
  echo "créée : #$n $url (en cas d'échec ensuite, reprendre avec task.sh set $n …)" >&2
  item=$(gh project item-add "$GH_PROJECT_NUMBER" --owner "$GH_PROJECT_OWNER" --url "$url" --format json | jq -r .id)
  gh_set_field "$item" Status "$(TODO_STATUS)" "$fj" "$pid"
  gh_set_field "$item" Priorité "$prio" "$fj" "$pid"
  gh_set_field "$item" Catégorie "$cat" "$fj" "$pid"
  gh_set_field "$item" Domaine "$dom" "$fj" "$pid"
  echo "#$n $url"
}

gh_set() { # <n> <champ> <valeur>
  local m item t
  m=$(gh_meta "$1")
  item=$(gh_ensure_item "$1" "$m")
  gh_set_field "$item" "$2" "$3"
  # Catégorie et Domaine ont leur label, et la Catégorie détermine le type d'une issue : les garder alignés
  case $2 in
    Catégorie)
      if [[ $(jq -r .kind <<<"$m") == Issue ]]; then
        t=$(gh_type_for "$3")
        [[ -z $t ]] || gh issue edit "$1" --repo "$REPO" --type "$t" >/dev/null
      fi
      gh_sync_label "$1" catégorie "$3" ;;
    Domaine) gh_sync_label "$1" domaine "$3" ;;
  esac
  echo "#$1 : $2 = $3"
}

gh_show() {
  gh_meta "$1" | jq -r --arg n "$1" '"#\($n) \(.title) [\(.kind) \(.state)] labels: \(.labels | join(", "))", "  assignés : \(.assignees | join(", "))", (.fields | to_entries[] | select(.key != "Title") | "  \(.key) : \(.value)")'
}

gh_pr() { # <pr> <issue>
  local pr=$1 iss=$2 pm im prio cat dom fj pid who cur item
  pm=$(gh_meta "$pr"); im=$(gh_meta "$iss")
  [[ $(jq -r .kind <<<"$pm") == PullRequest ]] || die "#$pr n'est pas une PR"
  [[ $(jq -r .kind <<<"$im") == Issue ]] || die "#$iss n'est pas une issue"
  prio=$(jq -r '.fields["Priorité"] // empty' <<<"$im"); cat=$(jq -r '.fields["Catégorie"] // empty' <<<"$im"); dom=$(jq -r '.fields["Domaine"] // empty' <<<"$im")
  # rien n'est écrit tant que l'issue est incomplète
  [[ -n $prio && -n $cat && -n $dom ]] || die "l'issue #$iss n'a pas Priorité, Catégorie et Domaine (task.sh set $iss <champ> <valeur>)"
  fj=$(gh_fields_json); pid=$(gh_project_id)
  # assigné : celui de l'issue, sinon le compte gh de la session
  who=$(jq -r '.assignees[0] // empty' <<<"$im"); [[ -n $who ]] || who=$(gh api user | jq -r .login)
  jq -e --arg w "$who" 'any(.assignees[]; . == $w)' <<<"$pm" >/dev/null ||
    gh api -X POST "repos/$REPO/issues/$pr/assignees" -f "assignees[]=$who" >/dev/null
  cur=$(jq -r '.labels[]' <<<"$pm")
  gh_sync_label "$pr" domaine "$dom" "$cur"; gh_sync_label "$pr" catégorie "$cat" "$cur"
  if jq -e 'any(.labels[]; . == "agent")' <<<"$im" >/dev/null && ! grep -qxF agent <<<"$cur"; then
    gh api -X POST "repos/$REPO/issues/$pr/labels" -f 'labels[]=agent' >/dev/null
  fi
  item=$(gh_ensure_item "$pr" "$pm")
  gh_set_field "$item" Priorité "$prio" "$fj" "$pid"; gh_set_field "$item" Catégorie "$cat" "$fj" "$pid"
  gh_set_field "$item" Domaine "$dom" "$fj" "$pid"; gh_set_field "$item" Status "$(REVIEW_STATUS)" "$fj" "$pid"
  echo "PR #$pr : assignée à $who, $prio · $cat · $dom, Status $(REVIEW_STATUS) (d'après #$iss)"
  # la description n'est jamais réécrite ici : seulement signalée
  warn_pr_body "$pr" "$iss" "$(gh api "repos/$REPO/pulls/$pr" | jq -r '.body // ""')"
}

gh_report() { # <n> <fichier>
  local url
  url=$(gh issue comment "$1" --repo "$REPO" --body-file "$2")
  gh issue edit "$1" --repo "$REPO" --add-label "rapport d'agent" >/dev/null
  echo "#$1 : rapport posté ($url), label rapport d'agent"
}

gh_sync_labels() {
  local nums n m dom cat cur kind missing done_n=0 unlabelled=() u=""
  if [[ $1 == --all-open ]]; then
    [[ $# -eq 1 ]] || usage
    nums=$( { gh issue list --repo "$REPO" --state open --limit 1000 --json number | jq -r '.[].number'
              gh pr list --repo "$REPO" --state open --limit 1000 --json number | jq -r '.[].number'; } | sort -n)
  else
    nums=$(printf '%s\n' "$@")
  fi
  for n in $nums; do
    n=${n#\#}
    m=$(gh_meta "$n")
    dom=$(jq -r '.fields["Domaine"] // empty' <<<"$m"); cat=$(jq -r '.fields["Catégorie"] // empty' <<<"$m")
    cur=$(jq -r '.labels[]' <<<"$m")
    missing=""
    if [[ -n $dom ]]; then gh_sync_label "$n" domaine "$dom" "$cur"; else missing="Domaine"; fi
    if [[ -n $cat ]]; then gh_sync_label "$n" catégorie "$cat" "$cur"; else missing="$missing Catégorie"; fi
    if [[ -n $missing ]]; then
      kind=$(jq -r .kind <<<"$m"); [[ -n $(jq -r .item <<<"$m") ]] || missing="$missing hors-projet"
      u="$u#$n ($kind :$missing)"$'\n'
      unlabelled+=(x)
    fi
    done_n=$((done_n + 1))
  done
  echo "traités : $done_n"
  if [[ ${#unlabelled[@]} -gt 0 ]]; then echo "incomplets : ${#unlabelled[@]}"; printf '  %s\n' "${u%$'\n'}"; fi
  return 0
}

# gh_label_names : noms des labels existants du dépôt
gh_label_names() { gh label list --repo "$REPO" --limit 1000 --json name | jq -r '.[].name'; }

gh_setup() {
  local have spec name color desc d c fj f opts missing field
  have=$(gh_label_names)
  create_label() { # nom couleur description
    if grep -qxF -- "$1" <<<"$have"; then return 0; fi
    gh label create "$1" --repo "$REPO" --color "$2" --description "$3" >/dev/null && echo "label créé : $1"
  }
  for d in "${DOMAINS[@]}"; do create_label "domaine: $d" 1d76db "Domaine : $d"; done
  for c in "${CATEGORIES[@]}"; do create_label "catégorie: $c" 0e8a16 "Catégorie : $c"; done
  for spec in "${FIXED_LABELS[@]}"; do IFS='|' read -r name color desc <<<"$spec"; create_label "$name" "$color" "$desc"; done
  # champs du projet : créés s'ils manquent (sauf Status, que gh ne sait pas éditer)
  fj=$(gh_fields_json)
  for field in Priorité Catégorie Domaine; do
    opts=$(values_of "$field" | paste -sd, -)
    if ! jq -e --arg n "$field" '.fields[] | select(.name==$n)' <<<"$fj" >/dev/null; then
      gh project field-create "$GH_PROJECT_NUMBER" --owner "$GH_PROJECT_OWNER" --name "$field" --data-type SINGLE_SELECT --single-select-options "$opts" >/dev/null &&
        echo "champ créé : $field ($opts)"
    fi
  done
  if ! jq -e '.fields[] | select(.name=="Échéance")' <<<"$fj" >/dev/null; then
    gh project field-create "$GH_PROJECT_NUMBER" --owner "$GH_PROJECT_OWNER" --name "Échéance" --data-type DATE >/dev/null && echo "champ créé : Échéance"
  fi
  # options manquantes (champ existant) : à ajouter dans l'interface du projet
  fj=$(gh_fields_json)
  for field in Status Priorité Catégorie Domaine; do
    missing=""
    while IFS= read -r c; do
      jq -e --arg n "$field" --arg v "$c" '.fields[] | select(.name==$n) | .options[]? | select(.name==$v)' <<<"$fj" >/dev/null || missing="$missing, $c"
    done < <(values_of "$field")
    [[ -z $missing ]] || echo "À FAIRE dans l'interface du projet : ajouter au champ $field les options ${missing#, }" >&2
  done
  echo "setup terminé (GitHub : $REPO, projet $GH_PROJECT_OWNER/$GH_PROJECT_NUMBER, branche d'intégration $BASE_BRANCH)"
}

# ===============================================================================================================
# GITLAB (CE : pas de labels exclusifs, pas de champs : labels à portée, exclusivité tenue par ce script)
# ===============================================================================================================

gl_p() { urlenc "$REPO"; }
# gl <méthode> <chemin> [json] : appel à l'API REST du projet ; le corps JSON est lu sur stdin
gl() {
  local method=$1 path=$2 body=${3-}
  if [[ -n $body ]]; then
    printf '%s' "$body" | glab api --hostname "$GITLAB_HOST" -X "$method" "projects/$(gl_p)/$path" --input -
  else
    glab api --hostname "$GITLAB_HOST" -X "$method" "projects/$(gl_p)/$path" </dev/null
  fi
}

gl_path() { if [[ $1 == mr ]]; then echo "merge_requests/$2"; else echo "issues/$2"; fi; }

# gl_meta <kind> <n> : JSON normalisé : kind, title, state (opened|closed|merged), labels, assignees (logins), body, due
gl_meta() {
  gl GET "$(gl_path "$1" "$2")" | jq -c --arg k "$1" '{kind: (if $k == "mr" then "MergeRequest" else "Issue" end), title: .title, state: .state,
    labels: (.labels // []), assignees: [(.assignees // [])[].username], body: (.description // ""), due: (.due_date // "")}'
}

# gl_scope_labels <labels-json> <portée> <valeur> : le tableau de labels avec une seule valeur dans la portée (exclusivité)
gl_scope_labels() {
  jq -c --arg s "$2::" --arg w "$2::$3" '[.[] | select(startswith($s) | not)] + [$w]' <<<"$1"
}

# gl_scope_value <meta-json> <portée> : valeur de la portée (la première), vide s'il n'y en a pas
gl_scope_value() { jq -r --arg s "$2::" '[.labels[] | select(startswith($s))][0] // "" | ltrimstr($s)' <<<"$1"; }

# gl_user_id <login|@me> : identifiant numérique d'un compte
gl_user_id() {
  local id
  if [[ $1 == @me ]]; then id=$(glab api --hostname "$GITLAB_HOST" user | jq -r '.id // empty')
  else id=$(glab api --hostname "$GITLAB_HOST" "users?username=$(urlenc "$1")" | jq -r '.[0].id // empty'); fi
  [[ -n $id ]] || die "compte GitLab introuvable : $1"
  echo "$id"
}

# gl_put_labels <kind> <n> <labels-json> [état] : remplace les labels (et ouvre ou ferme l'issue si un état est donné)
gl_put_labels() {
  local body
  body=$(jq -nc --argjson l "$3" --arg e "${4-}" '{labels: ($l | join(","))} + (if $e == "" then {} else {state_event: $e} end)')
  gl PUT "$(gl_path "$1" "$2")" "$body" >/dev/null
}

gl_new() {
  local title=$1 prio=$2 cat=$3 dom=$4 labels l who body resp iid url
  shift 4; [[ $# -gt 0 ]] && shift
  who=$(gl_user_id "${TASK_ASSIGNEE:-${DEFAULT_ASSIGNEE:-@me}}")
  labels=$(jq -nc --arg a "status::$(TODO_STATUS)" --arg b "priorité::$prio" --arg c "catégorie::$cat" --arg d "domaine::$dom" '[$a,$b,$c,$d]')
  for l in "$@"; do labels=$(jq -c --arg l "$l" '. + [$l]' <<<"$labels"); done
  if [[ -n $BODYFILE ]]; then
    body=$(jq -nc --arg t "$title" --rawfile d "$BODYFILE" --argjson l "$labels" --argjson a "$who" '{title:$t, description:$d, labels:($l|join(",")), assignee_ids:[$a]}')
  else
    body=$(jq -nc --arg t "$title" --argjson l "$labels" --argjson a "$who" '{title:$t, description:"", labels:($l|join(",")), assignee_ids:[$a]}')
  fi
  resp=$(gl POST issues "$body")
  iid=$(jq -r .iid <<<"$resp"); url=$(jq -r .web_url <<<"$resp")
  echo "#$iid $url"
}

gl_set() { # <kind> <n> <champ> <valeur>
  local kind=$1 n=$2 field=$3 value=$4 m labels state="" body
  m=$(gl_meta "$kind" "$n")
  case $field in
    Échéance)
      [[ $kind == issue ]] || die "pas d'échéance sur une MR"
      gl PUT "issues/$n" "$(jq -nc --arg d "$value" '{due_date:$d}')" >/dev/null ;;
    *)
      labels=$(gl_scope_labels "$(jq -c .labels <<<"$m")" "$(scope_of "$field")" "$value")
      if [[ $field == Status && $kind == issue ]]; then
        # terminé ferme l'issue, tout autre statut la rouvre (CE n'a pas de colonne qui ferme)
        if [[ $value == "$(DONE_STATUS)" ]]; then [[ $(jq -r .state <<<"$m") == opened ]] && state=close
        else [[ $(jq -r .state <<<"$m") == closed ]] && state=reopen; fi
      fi
      gl_put_labels "$kind" "$n" "$labels" "$state" ;;
  esac
  echo "$(ref_str "$kind" "$n") : $field = $value"
}

scope_of() { case $1 in Status) echo status ;; Priorité) echo priorité ;; Catégorie) echo catégorie ;; Domaine) echo domaine ;; esac; }
ref_str() { if [[ $1 == mr ]]; then echo "!$2"; else echo "#$2"; fi; }

gl_show() { # <kind> <n>
  local m
  m=$(gl_meta "$1" "$2")
  jq -r --arg r "$(ref_str "$1" "$2")" '"\($r) \(.title) [\(.kind) \(.state)] labels: \(.labels | join(", "))", "  assignés : \(.assignees | join(", "))",
    (if .due != "" then "  Échéance : \(.due)" else empty end)' <<<"$m"
  local f
  for f in Status Priorité Catégorie Domaine; do
    echo "  $f : $(gl_scope_value "$m" "$(scope_of "$f")")"
  done
}

gl_pr() { # <mr> <issue>
  local mr=$1 iss=$2 mm im scope val labels who whoid issue_labels
  mm=$(gl_meta mr "$mr"); im=$(gl_meta issue "$iss")
  labels=$(jq -c .labels <<<"$mm")
  for scope in priorité catégorie domaine; do
    val=$(gl_scope_value "$im" "$scope")
    [[ -n $val ]] || die "l'issue #$iss n'a pas de label $scope::… (task.sh set $iss <champ> <valeur>)"
    labels=$(gl_scope_labels "$labels" "$scope" "$val")
  done
  labels=$(gl_scope_labels "$labels" status "$(REVIEW_STATUS)")
  if jq -e 'any(.labels[]; . == "agent")' <<<"$im" >/dev/null && ! jq -e 'any(.[]; . == "agent")' <<<"$labels" >/dev/null; then
    labels=$(jq -c '. + ["agent"]' <<<"$labels")
  fi
  who=$(jq -r '.assignees[0] // empty' <<<"$im"); [[ -n $who ]] || who=@me
  whoid=$(gl_user_id "$who")
  gl PUT "merge_requests/$mr" "$(jq -nc --argjson l "$labels" --argjson a "$whoid" '{labels: ($l | join(",")), assignee_ids: [$a]}')" >/dev/null
  issue_labels=$(gl_scope_labels "$(jq -c .labels <<<"$im")" status "$(REVIEW_STATUS)")
  gl_put_labels issue "$iss" "$issue_labels"
  echo "MR !$mr : assignée à ${who#@}, $(gl_scope_value "$im" priorité) · $(gl_scope_value "$im" catégorie) · $(gl_scope_value "$im" domaine), status::$(REVIEW_STATUS), issue #$iss aussi"
  warn_pr_body "!$mr" "$iss" "$(jq -r .body <<<"$mm")"
}

gl_report() { # <n> <fichier>
  local n=$1 m labels
  gl POST "issues/$n/notes" "$(jq -nc --rawfile b "$2" '{body:$b}')" >/dev/null
  m=$(gl_meta issue "$n")
  if ! jq -e 'any(.labels[]; . == "rapport d'"'"'agent")' <<<"$m" >/dev/null; then
    labels=$(jq -c '.labels + ["rapport d'"'"'agent"]' <<<"$m")
    gl_put_labels issue "$n" "$labels"
  fi
  echo "#$n : rapport posté, label rapport d'agent"
}

gl_sync_labels() {
  local items="" n kind m scope val missing conflicts done_n=0 bad="" labels
  if [[ $1 == --all-open ]]; then
    [[ $# -eq 1 ]] || usage
    items=$( { glab api --hostname "$GITLAB_HOST" --paginate "projects/$(gl_p)/issues?state=opened&per_page=100" | jq -r '.[].iid | "issue \(.)"'
               glab api --hostname "$GITLAB_HOST" --paginate "projects/$(gl_p)/merge_requests?state=opened&per_page=100" | jq -r '.[].iid | "mr \(.)"'; } )
  else
    for n in "$@"; do parse_ref "$n"; items="$items$REF_KIND $REF_N"$'\n'; done
  fi
  while read -r kind n <&3; do
    [[ -n ${n-} ]] || continue
    m=$(gl_meta "$kind" "$n")
    missing=""; conflicts=""
    for scope in status priorité catégorie domaine; do
      [[ $scope == status && $kind == mr ]] && continue
      case $(jq -r --arg s "$scope::" '[.labels[] | select(startswith($s))] | length' <<<"$m") in
        0) missing="$missing $scope" ;;
        1) ;;
        *) conflicts="$conflicts $scope" ;;
      esac
    done
    # une issue fermée porte le statut terminé (la fermeture ne passe pas toujours par task.sh)
    if [[ $kind == issue && $(jq -r .state <<<"$m") == closed && $(gl_scope_value "$m" status) != "$(DONE_STATUS)" ]]; then
      labels=$(gl_scope_labels "$(jq -c .labels <<<"$m")" status "$(DONE_STATUS)")
      gl_put_labels issue "$n" "$labels"
      m=$(gl_meta issue "$n"); missing=${missing/ status/}
    fi
    [[ -z $missing && -z $conflicts ]] || bad="$bad  $(ref_str "$kind" "$n") :${missing:+ manque$missing}${conflicts:+ plusieurs valeurs$conflicts (garder une seule, task.sh set)}"$'\n'
    done_n=$((done_n + 1))
  done 3<<<"$items"
  echo "traités : $done_n"
  [[ -z $bad ]] || { echo "incomplets :"; printf '%s' "$bad"; }
  return 0
}

gl_setup() {
  local have spec name color desc s v f
  have=$(glab api --hostname "$GITLAB_HOST" --paginate "projects/$(gl_p)/labels?per_page=100" | jq -r '.[].name')
  create_label() { # nom couleur description
    if grep -qxF -- "$1" <<<"$have"; then return 0; fi
    gl POST labels "$(jq -nc --arg n "$1" --arg c "#$2" --arg d "$3" '{name:$n, color:$c, description:$d}')" >/dev/null && echo "label créé : $1"
  }
  for f in Status Priorité Catégorie Domaine; do
    case $f in Status) color=5843ad ;; Priorité) color=d9534f ;; Catégorie) color=0e8a16 ;; Domaine) color=1d76db ;; esac
    s=$(scope_of "$f")
    while IFS= read -r v; do create_label "$s::$v" "$color" "$f : $v"; done < <(values_of "$f")
  done
  for spec in "${FIXED_LABELS[@]}"; do IFS='|' read -r name color desc <<<"$spec"; create_label "$name" "$color" "$desc"; done
  echo "setup terminé (GitLab : $GITLAB_HOST/$REPO, branche d'intégration $BASE_BRANCH)"
  echo "Tableau : à créer dans l'interface (Plan > Tableaux de tickets), une liste par label status::… (voir APPLIQUER.md)."
}

# ===============================================================================================================
# Commandes

cmd=${1:-}; shift || true
case $cmd in ''|-h|--help|help) usage ;; esac
load_conf
case $cmd in
  new)
    [[ $# -ge 4 ]] || usage
    # tout est validé avant le premier appel à la forge
    check_value Priorité "$2"; check_value Catégorie "$3"; check_value Domaine "$4"
    read_body "${5:-}"
    if [[ $FORGE == github ]]; then gh_new "$@"; else gl_new "$@"; fi ;;
  set|status)
    if [[ $cmd == status ]]; then [[ $# -eq 2 ]] || usage; set -- "$1" Status "$2"; fi
    [[ $# -eq 3 ]] || usage
    parse_ref "$1"; check_value "$2" "$3"
    if [[ $FORGE == github ]]; then gh_set "$REF_N" "$2" "$3"; else gl_set "$REF_KIND" "$REF_N" "$2" "$3"; fi ;;
  show)
    [[ $# -eq 1 ]] || usage
    parse_ref "$1"
    if [[ $FORGE == github ]]; then gh_show "$REF_N"; else gl_show "$REF_KIND" "$REF_N"; fi ;;
  pr)
    [[ $# -eq 2 ]] || usage
    pr=${1#!}; pr=${pr#\#}; iss=${2#\#}
    [[ $pr =~ ^[0-9]+$ && $iss =~ ^[0-9]+$ ]] || usage
    if [[ $FORGE == github ]]; then gh_pr "$pr" "$iss"; else gl_pr "$pr" "$iss"; fi ;;
  report)
    [[ $# -eq 2 ]] || usage
    parse_ref "$1"
    [[ -f $2 && -r $2 ]] || die "rapport illisible : $2"
    refuse_chemins_locaux "$2" "rapport"
    if [[ $FORGE == github ]]; then gh_report "$REF_N" "$2"; else gl_report "$REF_N" "$2"; fi ;;
  sync-labels)
    [[ $# -ge 1 ]] || usage
    if [[ $FORGE == github ]]; then gh_sync_labels "$@"; else gl_sync_labels "$@"; fi ;;
  setup)
    [[ $# -eq 0 ]] || usage
    if [[ $FORGE == github ]]; then gh_setup; else gl_setup; fi ;;
  *) usage ;;
esac
