---
name: project-pr
description: "Ouvrir, préparer ou mettre à jour une pull request GitHub ou une merge request GitLab vers la branche d'intégration du projet : branche liée au ticket, contrôles locaux, titre, description avec « Closes #n », champs, labels, assigné et statut. Rien n'arrive sur la branche d'intégration sans PR/MR. À charger avant tout push de branche, toute ouverture ou mise à jour de PR/MR, et avant de proposer une fusion. Mots-clés : PR, MR, pull request, merge request, push, branche, Closes, fusion."
---

# PR et MR du projet

Dans ce texte, « PR » désigne aussi la MR de GitLab. Le suivi (tickets, champs, labels) est décrit par le skill
`project-tasks` : la forge est la seule source de vérité, la PR/MR y a sa place comme le ticket. Forge, dépôt et branche
d'intégration : `.agents/project.conf` (`FORGE`, `REPO`, `GITLAB_HOST`, `BASE_BRANCH` ; les commandes ci-dessous disent
`<REPO>` et `<BRANCHE>`). Sur GitLab, `glab` s'adresse à l'instance de `GITLAB_HOST` (dépôt courant, ou
`GITLAB_HOST=<hôte>` dans l'environnement, ou `--repo <hôte>/<REPO>`).

## Règles

1. **Tout changement arrive sur `<BRANCHE>` par une PR/MR**, jamais par un push direct. Le travail se fait sur la branche du
   ticket, la branche est poussée, la PR/MR est ouverte vers `<BRANCHE>`, et la fusion se fait par elle, une fois la CI
   verte. **Un agent ne pousse ni n'ouvre de PR/MR sans le feu vert de l'humain** (`AGENTS.md` racine) : il prépare, montre
   les commandes, l'humain décide. Il ne fusionne pas non plus sans ce feu vert.
2. **Un ticket par PR/MR.** Chercher le ticket d'abord, le créer sinon (`project-tasks`, règle 0). Une PR/MR qui couvre
   plusieurs sujets se découpe.
3. **Branche liée au ticket.** GitHub : `gh issue develop <n> --repo <REPO> --base <BRANCHE> --checkout` (la branche et la PR
   qui en sortent sont liées au ticket ; pas de branche créée à la main). GitLab : branche `<n>-<slug>` créée depuis
   `origin/<BRANCHE>` (`git switch -c <n>-<slug> origin/<BRANCHE>`), le lien se fait par `Closes #<n>` dans la MR.
4. **Contrôles locaux avant d'ouvrir et avant chaque push**, pour les zones touchées : les tests et contrôles du
   `AGENTS.md` racine et de la zone (section « Commandes »), et `python3 -I -B scripts/agents_index.py --check`. Rapporter le
   bilan tel quel ; un contrôle non lancé n'est pas un succès.
5. **Titre** au format Conventional Commits, en français (`feat(zone): …`, `fix(zone): …`, `docs: …`), sans mention d'IA.
6. **Description** : `Closes #<n>` sur sa propre ligne (marche à l'identique sur GitHub et GitLab : la fusion ferme le
   ticket), puis ce qui change, puis comment c'est vérifié (commandes lancées et leur résultat), puis ce qui reste à
   essayer. Aucun secret, aucun chemin local (`project-tasks`, règle 13) ; `task.sh pr` avertit s'il en trouve un. Le
   squelette est dans `.github/pull_request_template.md` (GitHub) ou `.gitlab/merge_request_templates/Default.md`
   (GitLab). Aucun trailer d'attribution (`Co-Authored-By`, « Generated with … »).
7. **Champs, labels, assigné, statut** : une fois la PR/MR ouverte, `.agents/skills/project-tasks/scripts/task.sh pr <n> <ticket>`
   (`<n>` : numéro de la PR ou de la MR). Il copie Priorité, Catégorie, Domaine et le label `agent` du ticket vers la PR/MR,
   l'assigne à l'assigné du ticket (sinon au compte connecté) et la met en statut « en revue » (GitLab : le ticket aussi).
   Il avertit, sans réécrire la description, quand `Closes #<ticket>` manque.
8. **Mise à jour** : après un push sur la branche, relancer les contrôles locaux d'abord. Si le ticket change de Priorité, de
   Catégorie ou de Domaine, relancer `task.sh pr`. Un changement de périmètre se note en commentaire du ticket
   (`checkpoint: … · next: …`), pas dans une nouvelle PR/MR.
9. **Fusion** : par la PR/MR seulement, quand la CI est verte sur son dernier commit et que le changement est validé par
   l'humain (`AGENTS.md`, « Méthode »). Conflit avec `<BRANCHE>` : prévoir avec
   `git merge-tree --write-tree --name-only origin/<BRANCHE> HEAD` (sortie 1 = conflit) ; l'humain lance la fusion, l'agent
   résout ; `INDEX.md` se régénère (`python3 -I -B scripts/agents_index.py`), jamais à la main.

## Séquence

GitHub :

```sh
gh issue develop 42 --repo <REPO> --base <BRANCHE> --checkout     # branche liée au ticket
# … travail, contrôles locaux (règle 4), puis avec le feu vert de l'humain :
git push -u origin HEAD
gh pr create --repo <REPO> --base <BRANCHE> --title "fix(zone): …" --body-file corps.md
.agents/skills/project-tasks/scripts/task.sh pr <pr> 42
gh pr checks <pr> --repo <REPO> --watch                          # CI de la PR
```

GitLab :

```sh
git switch -c 42-correction origin/<BRANCHE>                      # branche du ticket
# … travail, contrôles locaux (règle 4), puis avec le feu vert de l'humain :
git push -u origin HEAD
glab mr create --repo <REPO> --target-branch <BRANCHE> --title "fix(zone): …" --description-file corps.md --push=false --yes
.agents/skills/project-tasks/scripts/task.sh pr '!<mr>' 42       # ou <mr> sans « ! »
glab ci status --repo <REPO>                                      # pipeline de la MR
```

`corps.md` contient `Closes #42` sur sa propre ligne. L'humain peut aussi ouvrir la PR/MR dans l'interface : le modèle de
description s'y charge seul.
