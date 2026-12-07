# Skills du dépôt

Skills propres au projet, lus par Claude (`.claude/skills/<nom>`, lien relatif vers ce dossier) et par les autres agents
(Codex…). Valeurs et forge : `.agents/project.conf`.

| Skill | Rôle |
| --- | --- |
| `project-tasks` | Tickets, champs, labels et statuts sur la forge (GitHub ou GitLab) ; `scripts/task.sh` |
| `project-pr` | Ouvrir ou mettre à jour une PR (GitHub) ou une MR (GitLab) vers la branche d'intégration : branche liée au ticket, contrôles locaux, `Closes #n`, `task.sh pr` ; rien n'arrive sur la branche d'intégration sans PR/MR |

Renommer un skill (`<projet>-tasks`, `<projet>-pr`) : renommer le dossier, le lien dans `.claude/skills/`, le champ
`name` du frontmatter et chaque référence (`grep -rl project-tasks .`).
