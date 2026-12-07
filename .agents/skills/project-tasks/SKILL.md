---
name: project-tasks
description: Suivi des tâches du projet sur la forge (GitHub avec un projet Projects v2, ou GitLab avec des labels à portée). À charger avant de créer, reprendre, faire avancer ou clore une tâche, de noter un suivi ou un point différé, ou de chercher où en est un sujet.
---

# Tâches du projet

Source de vérité unique : la forge. Sur **GitHub**, les issues et PR du dépôt, suivies dans le projet (Projects v2) dont
les champs sont Status, Priorité, Catégorie, Domaine, Échéance. Sur **GitLab** (CE, sans champs ni exclusivité des
labels), les issues et MR du projet, dont les champs sont des **labels à portée** : `status::…`, `priorité::…`,
`catégorie::…`, `domaine::…` (une seule valeur par portée : `task.sh` retire les autres, la CE ne le fait pas) ; le tableau
(board) se construit sur les labels `status::…`. Un agent n'ouvre ni carnet, ni fichier de suivi, ni liste dans un
compte rendu en parallèle : l'état d'une tâche est son ticket (statut, champs, liens, PR/MR liée). PR/MR : skill
`project-pr`.

Forge, dépôt, branche d'intégration et valeurs permises : `.agents/project.conf` (`FORGE`, `REPO`, `GITLAB_HOST`,
`BASE_BRANCH`, `STATUSES`, `PRIORITIES`, `CATEGORIES`, `DOMAINS`, `DEFAULT_ASSIGNEE`). Les commandes ci-dessous disent
`<BRANCHE>` et `<REPO>` : lire leurs valeurs dans ce fichier. `task.sh` refuse toute valeur hors de ces listes.

**Autorisation.** Donnée par le porteur du projet le 2026-12-07, à l'application du cadrage : les agents créent,
commentent, étiquettent, font avancer et ferment les tickets du dépôt sans demander au préalable ; cela ne couvre ni
les PR/MR, ni les pushs, ni les autres dépôts.

Outils : `gh` (droits `repo` et `project`) ou `glab` (droit `api`), et `jq`. Les écritures de champs et de labels passent
par `scripts/task.sh`, qui résout tout en direct (aucun identifiant figé).

## Champs et valeurs

| Champ | Valeurs |
| --- | --- |
| Status | quatre valeurs de `STATUSES`, dans l'ordre : à faire, en cours, en revue, terminé (GitLab : `terminé` ferme l'issue, un autre statut la rouvre) |
| Priorité | `PRIORITIES`, de la plus haute à la plus basse |
| Catégorie | `CATEGORIES` (ex. Fonctionnalité, Bug, Maintenance, Documentation, Sécurité, Suivi : travail issu d'un autre ticket ou d'une revue) |
| Domaine | `DOMAINS` : les zones du projet (Accueil : horloge, blocs et grille de l'écran d'accueil ; Pages : les quatre pages des bords, tiroir d'apps, flux, widgets, notes ; Apps : catégories, familles, icônes, profils ; Paramètres : écran et dialogues des réglages, préférences et leur migration ; Build : Gradle, dépendances, CI, release ; Docs : README, CONTRIBUTING, `AGENTS.md` ; Pilotage : organisation du travail et cadrage) |
| Échéance | date `AAAA-MM-JJ`, seulement s'il y en a une (GitHub : champ du projet ; GitLab : date d'échéance de l'issue) |

Labels du dépôt (créés par `task.sh setup`) : `bloqué` (blocage hors du dépôt, décrit en commentaire), `décision requise`
(question posée dans le ticket), `agent` (tâche réalisée par un agent IA), `rapport d'agent` (ticket qui porte en
commentaire le rapport d'une tâche : `task.sh report`, règle 13).

- **GitHub** : Domaine et Catégorie existent aussi comme labels, obligatoires sur toute issue et toute PR
  (`domaine: Moteur`, `catégorie: Bug`, un par famille). Les champs du projet font foi : `task.sh` pose et échange les
  labels avec eux, `task.sh sync-labels` les remet en phase. Jamais d'édition du label seul sans le champ. Pas de label
  de priorité. Type d'issue (si l'organisation en définit) : `Bug` pour la Catégorie Bug, `Feature` pour
  Fonctionnalité, `Task` pour le reste ; `task.sh new` le pose seul, et l'ignore sans erreur s'il n'existe pas.
- **GitLab** : les quatre portées (`status::`, `priorité::`, `catégorie::`, `domaine::`) sont le champ lui-même ; toute
  issue et toute MR en porte une valeur de `priorité`, `catégorie` et `domaine` (une MR n'a pas de `status` obligatoire,
  `task.sh pr` lui pose `status::<en revue>`). Ne jamais poser deux valeurs d'une même portée à la main : passer par
  `task.sh set`, ou `task.sh sync-labels` pour détecter un conflit.

Assignation : un ticket est assigné à la personne qui la porte, humain ou agents qui travaillent pour lui. Un agent tourne
sous le compte de son humain : `task.sh new` assigne `DEFAULT_ASSIGNEE` (vide : le compte connecté, `@me`), ou
`TASK_ASSIGNEE=<login>` pour créer un ticket destiné à un autre. Changer de porteur : GitHub
`gh issue edit <n> --repo <REPO> --add-assignee <b> --remove-assignee <a>` ; GitLab
`glab api -X PUT "projects/<REPO encodé>/issues/<n>" -f 'assignee_ids[]=<id>'` (ou l'interface). Ses tâches :
GitHub `gh issue list --repo <REPO> --assignee @me` ; GitLab `glab issue list --repo <REPO> --assignee @me`.

## Opérations

Chemin du script : `.agents/skills/project-tasks/scripts/task.sh` depuis la racine du dépôt. Même syntaxe sur les deux
forges ; sur GitLab, une MR se désigne par `!<n>` (numéros d'issues et de MR distincts), sur GitHub `#` et `!` sont ignorés.

```sh
# créer : ticket + Status « à faire », Priorité, Catégorie, Domaine (+ labels miroirs sur GitHub) ; autres labels en fin de ligne
.agents/skills/project-tasks/scripts/task.sh new "Refuser les imports de plus de 8 Mo" Basse Suivi Docs corps.md
.agents/skills/project-tasks/scripts/task.sh new "Lot fix-x : …" Haute Bug Docs corps.md agent
.agents/skills/project-tasks/scripts/task.sh status 42 "En cours"
.agents/skills/project-tasks/scripts/task.sh set 42 Échéance 2026-12-15
.agents/skills/project-tasks/scripts/task.sh set 42 Domaine Docs     # change le champ ou la portée et, sur GitHub, échange le label miroir (idem Catégorie)
.agents/skills/project-tasks/scripts/task.sh show 42                 # titre, état, labels, assignés, champs (GitLab : show '!7' pour une MR)
.agents/skills/project-tasks/scripts/task.sh pr 57 42                # PR (GitLab : MR) 57 liée à l'issue 42 : champs, labels, assigné, « en revue » (skill project-pr)
.agents/skills/project-tasks/scripts/task.sh report 42 rapport.md    # poste le rapport en commentaire + label « rapport d'agent » ; refusé s'il cite un chemin local
.agents/skills/project-tasks/scripts/task.sh sync-labels --all-open  # GitHub : remet les labels en phase avec les champs ; GitLab : signale les portées manquantes ou en double (ou : sync-labels 42 '!7')
.agents/skills/project-tasks/scripts/task.sh setup                   # crée les labels manquants (et, GitHub, les champs du projet) ; idempotent
```

Ce que `task.sh` ne couvre pas, par forge (remplacer `<REPO>` par la valeur de `.agents/project.conf` ; sur GitLab,
`<REPO encodé>` est le chemin avec `/` remplacés par `%2F`) :

| Opération | GitHub | GitLab (glab) |
| --- | --- | --- |
| Chercher avant de créer | `gh issue list --repo <REPO> --state all --search "<mots>"` | `glab issue list --repo <REPO> --all --search "<mots>"` |
| Ce qui reste ouvert, par statut | `gh project item-list <N> --owner <O> --limit 300 --format json --jq '.items[] \| select(.status != "<terminé>") \| "\(.content.number) \(.status) \(.title)"'` | `glab issue list --repo <REPO> --label "status::<en cours>"` (une valeur à la fois), ou le tableau |
| Commenter, point d'étape | `gh issue comment 42 --repo <REPO> --body "checkpoint: … · next: …"` | `glab issue note 42 --repo <REPO> --message "checkpoint: … · next: …"` |
| Label `bloqué`, `décision requise` | `gh issue edit 42 --repo <REPO> --add-label "décision requise"` | `glab issue update 42 --repo <REPO> --label "décision requise"` (ajoute) ; retirer : `--unlabel "…"` |
| Branche liée au ticket | `gh issue develop 42 --repo <REPO> --base <BRANCHE> --checkout` | `glab issue update` ne crée pas de branche : `git switch -c 42-<slug> origin/<BRANCHE>`, et mettre `Closes #42` dans la MR |
| Clore sans le faire | `gh issue close 42 --repo <REPO> --reason "not planned" --comment "Raison : …"` | `glab issue close 42 --repo <REPO>` après un commentaire « Raison : … » (puis `task.sh status 42 "<terminé>"` pour le label) |
| Sous-ticket | `gh issue edit 42 --repo <REPO> --parent 2` ; `gh issue edit 2 --repo <REPO> --add-sub-issue 43,44` | **Pas de sous-tickets en CE** : lien « liée à » (`relates_to`) — `glab api -X POST "projects/<REPO encodé>/issues/2/links" -f target_project_id="<REPO encodé>" -f target_issue_iid=43` — et mention `Parent : #2` en tête du corps de l'enfant, et une liste `- [ ] #43` dans le parent |
| Bloqué par un autre ticket | `gh issue edit 42 --repo <REPO> --add-blocked-by 30` | lien « bloqué par » : même appel, `-f link_type=is_blocked_by` (non disponible en CE : repli sur `relates_to` et la mention « Bloqué par #30 » dans le corps) |

Les humains qui passent par l'interface web utilisent les modèles de tickets : GitHub `.github/ISSUE_TEMPLATE/`
(formulaires ; ils posent le label `catégorie: …` et le type, le Domaine, la Priorité et, pour une tâche, la Catégorie
restent à remplir sur le tableau, puis `task.sh sync-labels <n>`) ; GitLab `.gitlab/issue_templates/` (Bug,
Fonctionnalité, Tâche : le modèle propose les labels `catégorie::…` ; Domaine et Priorité à poser avec `task.sh set`).

## Règles

0. **Toute tâche a son ticket, avant de commencer** (règle du `AGENTS.md` racine). Chantier, lot d'agent, étape de plan,
   revue, suivi, décision attendue : le ticket (ou le sous-ticket) est créé avant le premier geste. Une session qui lance
   du travail sans ticket est en faute, même si le travail aboutit.
1. **Un ticket par sujet.** Titre en français, court, qui cite le sous-projet ou la spec quand il y en a une. Corps : le
   contexte, ce qui est attendu, les liens vers spec, notes et PR/MR. Chaque nouveau ticket reçoit Priorité, Catégorie et
   Domaine (`task.sh new` l'impose et pose le tout). Un ticket ou une PR/MR sans l'un d'eux est incomplet : `task.sh set`
   ou `task.sh sync-labels` le corrige.
2. **Capturer tout de suite.** Un suivi, un point différé (« ce qui reste » d'un compte rendu de chantier) ou un constat
   hors périmètre devient un ticket au moment où il apparaît, en Catégorie `Suivi`, avec un lien vers le ticket ou la
   PR/MR d'origine. Une mention dans un compte rendu final ne suffit pas.
3. **Réutiliser.** Chercher d'abord. Même travail encore ouvert : commenter le ticket existant. Ticket clos mais travail
   restant : nouveau ticket qui le cite.
4. **Statut tenu à jour.** `En cours` quand le travail commence, `En revue` quand une PR/MR est ouverte ou qu'une
   validation humaine est attendue (fin de chantier, `AGENTS.md` « Méthode »), `Terminé` par la fusion de la PR/MR
   (`Closes #n` dans la description) ou la clôture du ticket. GitHub : les workflows du projet (à activer dans ses
   réglages) font avancer le Status à l'ajout, à la PR liée, à la fermeture et à la fusion ; `task.sh` ne pose que ce
   qu'ils ne savent pas faire. GitLab : la fusion ferme l'issue, mais le label `status::…` se pose par `task.sh status`
   (la CE n'a pas d'automatisation de labels) ; `task.sh sync-labels` rattrape une issue fermée sans label « terminé ».
5. **Points d'étape en commentaire.** À chaque changement notable (lot lancé ou fini, vérification passée ou échouée,
   décision prise, travail mis en pause) : `checkpoint: <ce qui a changé> · next: <prochaine action>`. Une piste écartée
   s'ajoute en ` · écarté : <approche, erreur sans secret, raison>`.
6. **Blocages et décisions.** Bloqué par un autre ticket : lien natif (tableau ci-dessus). Bloqué par autre chose (accord
   du propriétaire, matériel, accès, personne) : label `bloqué` avec un commentaire qui nomme le blocage, retiré quand il
   est levé. `décision requise` avec la question dans le corps ; une fois tranchée, consigner la réponse en commentaire,
   retirer le label, et reporter la décision dans l'`AGENTS.md` concerné si elle est durable.
7. **Lots d'agents.** Un ticket par lot d'agent, label `agent`, assigné à l'humain qui l'a lancé, `En cours` au
   lancement avec un commentaire donnant le brief, `Terminé` à l'acceptation. Le rapport accepté est posté sur le ticket
   par `task.sh report <ticket> <fichier>` (règle 13). Un lot rattaché à un ticket plus large en devient un sous-ticket.
8. **Grands tickets.** Un ticket parapluie (un sous-projet, une version) porte des sous-tickets (GitHub : natifs ;
   GitLab CE : liens `relates_to` et liste de cases, tableau ci-dessus).
9. **Branches.** Quand le travail demande une branche, la lier au ticket (GitHub : `gh issue develop`, tableau
   ci-dessus ; GitLab : nom `<n>-<slug>`). Garder `Closes #n` dans la description de la PR/MR. Rien n'arrive sur la
   branche d'intégration sans PR/MR : skill `project-pr`.
10. **Reprise.** En début de session ou après une compaction : lister les tickets ouverts (commandes ci-dessus), lire les
    derniers commentaires de ceux du sujet en cours, repartir du dernier `next:`.
11. **Avant de conclure.** Tout fil ouvert (vérification en attente, essai à faire par l'humain, décision attendue,
    travail à moitié fait) devient un ticket ou un commentaire de point d'étape.
12. **Ce qui ne va jamais dans un ticket.** Aucun secret, jeton, clé, mot de passe ni donnée personnelle. Les détails
    d'une vulnérabilité non corrigée restent dans un ticket `bloqué` ou `décision requise`, confidentiel si la forge le
    permet (GitLab : case « confidentiel »), sans preuve d'exploitation.
13. **Jamais un chemin local seul.** Un agent d'un autre poste ne lit ni le répertoire personnel (`/home/…`, dossier
    Utilisateurs de macOS, `~/…`), ni `/tmp/…`, ni un `scratchpad/`, ni un worktree. Tout ce qu'un ticket, un commentaire
    ou une PR/MR cite est soit inclus dans le texte, soit rangé dans le dépôt (`docs/`, par une PR/MR) et cité par son
    chemin dans le dépôt ; un rapport de lot va en commentaire du ticket (`task.sh report`). Garde-fou : `task.sh new` et
    `task.sh report` refusent un fichier qui cite un chemin local, `task.sh pr` avertit pour la description de la PR/MR.
    Il ne voit pas un commentaire posté à la main : s'y appliquer la règle soi-même.
