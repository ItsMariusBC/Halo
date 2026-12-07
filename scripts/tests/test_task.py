#!/usr/bin/env python3
"""Tests de .agents/skills/project-tasks/scripts/task.sh sur les deux forges, sans réseau : de faux `gh` et `glab`
(dans le PATH) consignent chaque appel et tiennent un petit état (issues, MR, labels) dans un fichier JSON.

Lancer depuis la racine du dépôt : python3 -I -B scripts/tests/test_task.py
Autre shell : TASK_BASH=/bin/bash python3 -I -B scripts/tests/test_task.py (bash 3.2 de macOS)."""
import copy
import json
import os
from pathlib import Path
import subprocess
import tempfile
import unittest
from urllib.parse import unquote

TASK = Path(__file__).resolve().parents[2] / ".agents/skills/project-tasks/scripts/task.sh"
BASH = os.environ.get("TASK_BASH", "bash")

# Chemins locaux d'exemple, assemblés pour que ce fichier ne les cite pas en clair.
LOCAL_PATHS = ("/Us" + "ers/x/a.md", "/home/x/a", "~/a", "/tmp/a", "scratchpad/a", "/orca/workspaces/e/a", "/x/worktrees/a")

CONF = """FORGE={forge}
REPO={repo}
GITLAB_HOST={host}
BASE_BRANCH=main
GH_PROJECT_OWNER=org
GH_PROJECT_NUMBER=1
STATUSES=("À faire" "En cours" "En revue" "Terminé")
PRIORITIES=("Urgente" "Haute" "Moyenne" "Basse")
CATEGORIES=("Fonctionnalité" "Bug" "Maintenance" "Suivi")
DOMAINS=("Moteur" "Docs")
DEFAULT_ASSIGNEE={assignee}
"""

FAKE_GH = r'''#!/usr/bin/env python3
import json, sys, urllib.parse
a = sys.argv[1:]
st_path, log = "STATE", "LOG"
st = json.load(open(st_path))
open(log, "a").write(json.dumps(a) + "\n")
def save(): json.dump(st, open(st_path, "w"))
def out(x): print(x if isinstance(x, str) else json.dumps(x)); sys.exit(0)
j = " ".join(a)
def opt(name):
    return a[a.index(name) + 1] if name in a else None
if a[:2] == ["auth", "status"]: out("ok")
if a[:2] == ["project", "view"]: out({"id": "PID"})
if a[:2] == ["project", "field-list"]: out({"fields": st["fields"]})
if a[:2] == ["project", "item-add"]: out({"id": "NEWITEM"})
if a[:2] == ["project", "item-edit"]: out("")
if a[:2] == ["project", "field-create"]:
    st["created_fields"].append(opt("--name")); save(); out("")
if a[:2] == ["issue", "create"]: out("https://github.com/o/r/issues/7")
if a[:2] == ["issue", "comment"]: out("https://github.com/o/r/issues/42#c1")
if a[:2] == ["issue", "edit"]: out("")
if a[:2] == ["issue", "list"]: out([{"number": 42}])
if a[:2] == ["pr", "list"]: out([{"number": 57}])
if a[:2] == ["label", "list"]: out([{"name": n} for n in st["labels"]])
if a[:2] == ["label", "create"]:
    st["labels"].append(a[2]); save(); out("")
if a[0] == "api":
    if "issueTypes" in j: out({"data": {"repository": {"issueTypes": {"nodes": [{"name": t} for t in st["types"]]}}}})
    if "graphql" in a:
        n = next(x for x in a if x.startswith("n=")) [2:] if any(x.startswith("n=") for x in a) else a[a.index("-F") + 1][2:]
        i = st["issues"][n]
        fv = [{"name": v, "field": {"name": k}} for k, v in i["fields"].items()]
        out({"data": {"repository": {"issueOrPullRequest": {"__typename": i["kind"], "title": i["title"], "state": "OPEN", "body": i["body"],
             "labels": {"nodes": [{"name": l} for l in i["labels"]]}, "assignees": {"nodes": [{"login": l} for l in i["assignees"]]},
             "projectItems": {"nodes": [{"id": i["item"], "project": {"number": 1}, "fieldValues": {"nodes": fv}}] if i["item"] else []}}}}})
    if a[1] == "user": out({"login": "me"})
    method = opt("-X") or "GET"
    path = next(x for x in a[1:] if x.startswith("repos/"))
    n = path.split("/")[4] if len(path.split("/")) > 4 else ""
    if path.startswith("repos/o/r/pulls/"): out({"body": st["issues"][path.split("/")[-1]]["body"]})
    if method == "GET" and "/issues/" in path:
        i = st["issues"][n]; out({"html_url": "https://github.com/o/r/issues/" + n, "labels": [{"name": l} for l in i["labels"]]})
    if method == "POST" and path.endswith("/labels"):
        st["issues"][n]["labels"].append(a[a.index("-f") + 1].split("=", 1)[1]); save(); out("")
    if method == "DELETE" and "/labels/" in path:
        st["issues"][n]["labels"].remove(urllib.parse.unquote(path.split("/labels/")[1])); save(); out("")
    if method == "POST" and path.endswith("/assignees"): out("")
sys.stderr.write("faux gh : appel non prévu : " + j + "\n"); sys.exit(1)
'''

FAKE_GLAB = r'''#!/usr/bin/env python3
import json, sys, urllib.parse
a = sys.argv[1:]
st_path, log = "STATE", "LOG"
st = json.load(open(st_path))
stdin = "" if sys.stdin.isatty() else sys.stdin.read()
open(log, "a").write(json.dumps({"argv": a, "stdin": stdin}) + "\n")
def save(): json.dump(st, open(st_path, "w"))
def out(x): print(x if isinstance(x, str) else json.dumps(x)); sys.exit(0)
if a[0] != "api": sys.stderr.write("faux glab : appel non prévu\n"); sys.exit(1)
args = a[1:]
method = args[args.index("-X") + 1] if "-X" in args else "GET"
path = next(x for x in args if x.startswith("projects/") or x == "user" or x.startswith("users?"))
body = json.loads(stdin) if stdin else {}
if path == "user": out({"id": 1, "username": "me"})
if path.startswith("users?"):
    name = path.split("=", 1)[1]
    out([{"id": 2}] if name == "bob" else [])
rest = path.split("/", 2)[2]
def view(i):
    return {"iid": 0, "title": i["title"], "state": i["state"], "labels": i["labels"], "assignees": [{"username": u} for u in i["assignees"]],
            "description": i["description"], "due_date": i.get("due_date")}
def apply(i):
    if "labels" in body: i["labels"] = [l for l in body["labels"].split(",") if l]
    if "state_event" in body: i["state"] = {"close": "closed", "reopen": "opened"}[body["state_event"]]
    if "due_date" in body: i["due_date"] = body["due_date"]
    if "assignee_ids" in body: i["assignees"] = ["me" if x == 1 else "bob" for x in body["assignee_ids"]]
if rest.startswith("issues?") or rest.startswith("merge_requests?"):
    kind = rest.split("?")[0]
    out([{"iid": int(k)} for k, v in st[kind].items() if v["state"] == "opened"])
if rest.startswith("labels"):
    if method == "POST": st["labels"].append(body["name"]); save(); out("{}")
    out([{"name": n} for n in st["labels"]])
if rest == "issues" and method == "POST":
    iid = max(int(k) for k in st["issues"]) + 1
    st["issues"][str(iid)] = {"title": body["title"], "state": "opened", "labels": body["labels"].split(","), "assignees": ["me" if body["assignee_ids"] == [1] else "bob"],
                              "description": body["description"]}
    save(); out({"iid": iid, "web_url": "https://gl.test/g/p/-/issues/%d" % iid})
kind, _, tail = rest.partition("/")
num, _, sub = tail.partition("/")
if sub == "notes": st["notes"].append([num, body["body"]]); save(); out("{}")
i = st[kind][num]
if method == "GET": out(view(i))
if method == "PUT": apply(i); save(); out(view(i))
sys.stderr.write("faux glab : appel non prévu : " + " ".join(a) + "\n"); sys.exit(1)
'''

GH_FIELDS = [
    {"id": "F1", "name": "Status", "type": "ProjectV2SingleSelectField",
     "options": [{"id": "o" + str(n), "name": v} for n, v in enumerate(["À faire", "En cours", "En revue", "Terminé"])]},
    {"id": "F2", "name": "Priorité", "type": "ProjectV2SingleSelectField",
     "options": [{"id": "p" + str(n), "name": v} for n, v in enumerate(["Urgente", "Haute", "Moyenne", "Basse"])]},
    {"id": "F3", "name": "Catégorie", "type": "ProjectV2SingleSelectField",
     "options": [{"id": "c" + str(n), "name": v} for n, v in enumerate(["Fonctionnalité", "Bug", "Maintenance", "Suivi"])]},
    {"id": "F4", "name": "Domaine", "type": "ProjectV2SingleSelectField",
     "options": [{"id": "d" + str(n), "name": v} for n, v in enumerate(["Moteur", "Docs"])]},
    {"id": "F5", "name": "Échéance", "type": "ProjectV2Field"},
]


class Base(unittest.TestCase):
    forge = ""

    def setUp(self):
        folder = tempfile.TemporaryDirectory(prefix="task-test-")
        self.addCleanup(folder.cleanup)
        self.dir = Path(folder.name)
        self.repo = self.dir / "depot"
        (self.repo / ".agents").mkdir(parents=True)
        subprocess.run(["git", "init", "-q", str(self.repo)], check=True)
        self.bin = self.dir / "bin"
        self.bin.mkdir()
        self.log = self.dir / "calls.log"
        self.state_path = self.dir / "state.json"
        self.conf(forge=self.forge)
        self.env = {**os.environ, "PATH": f"{self.bin}:{os.environ['PATH']}"}
        self.env.pop("TASK_ASSIGNEE", None)
        self.env.pop("TASK_CONF", None)

    def conf(self, **kw):
        values = {"forge": "github", "repo": "o/r", "host": "", "assignee": "", **kw}
        if values["forge"] == "gitlab":
            values.update(repo="groupe/sous/projet", host="gitlab.test")
        (self.repo / ".agents/project.conf").write_text(CONF.format(**values))

    def install_fake(self, name, source, state):
        self.state_path.write_text(json.dumps(state))
        script = self.bin / name
        script.write_text(source.replace('"STATE"', repr(str(self.state_path))).replace('"LOG"', repr(str(self.log))))
        script.chmod(0o755)

    def run_task(self, *args, stdin=""):
        return subprocess.run([BASH, str(TASK), *args], cwd=self.repo, env=self.env, input=stdin, capture_output=True, text=True)

    def body(self, text):
        path = self.dir / "corps.md"
        path.write_text(text)
        return str(path)

    def state(self):
        return json.loads(self.state_path.read_text())

    def calls(self):
        if not self.log.exists():
            return []
        return [json.loads(line) for line in self.log.read_text().splitlines()]

    def assertNoCalls(self):
        self.assertEqual(self.calls(), [], "la forge a été appelée malgré le refus")


class CommonTests(Base):
    """Garde-fous communs : ils jouent avant tout appel à la forge, avec un faux qui échoue sur tout."""

    def setUp(self):
        super().setUp()
        for name in ("gh", "glab"):
            (self.bin / name).write_text(f'#!/bin/sh\necho "$@" >> "{self.log}"\nexit 1\n')
            (self.bin / name).chmod(0o755)

    def check_all_forges(self, check):
        for forge in ("github", "gitlab"):
            with self.subTest(forge=forge):
                self.conf(forge=forge)
                if self.log.exists():
                    self.log.unlink()
                check()
                self.assertNoCalls()

    def test_usage(self):
        def check():
            for args in ([], ["inconnu"], ["new", "titre"], ["set", "1", "Status"], ["status", "1"], ["report", "x", "y"],
                         ["pr", "1"], ["show"], ["setup", "x"], ["sync-labels"]):
                self.assertEqual(self.run_task(*args).returncode, 2, args)
        self.check_all_forges(check)

    def test_valeurs_hors_liste(self):
        def check():
            r = self.run_task("new", "T", "Inexistante", "Bug", "Moteur")
            self.assertEqual(r.returncode, 2)
            self.assertIn("valeur inconnue pour Priorité", r.stderr)
            self.assertIn("Urgente, Haute, Moyenne, Basse", r.stderr)
            self.assertEqual(self.run_task("new", "T", "Basse", "Bug", "Ailleurs").returncode, 2)
            self.assertEqual(self.run_task("new", "T", "Basse", "Pire", "Moteur").returncode, 2)
            self.assertEqual(self.run_task("set", "1", "Status", "Fini").returncode, 2)
            self.assertEqual(self.run_task("status", "1", "Fini").returncode, 2)
            self.assertEqual(self.run_task("set", "1", "Couleur", "rouge").returncode, 2)
            self.assertEqual(self.run_task("set", "1", "Échéance", "demain").returncode, 2)
            self.assertEqual(self.run_task("set", "abc", "Status", "En cours").returncode, 2)
        self.check_all_forges(check)

    def test_new_refuse_chemin_local(self):
        def check():
            for path in LOCAL_PATHS:
                r = self.run_task("new", "Titre", "Basse", "Suivi", "Moteur", self.body(f"voir {path}\n"))
                self.assertEqual(r.returncode, 2, path)
                self.assertIn("chemin local", r.stderr)
            r = self.run_task("new", "Titre", "Basse", "Suivi", "Moteur", "-", stdin="voir " + LOCAL_PATHS[0] + "\n")
            self.assertEqual(r.returncode, 2)
        self.check_all_forges(check)

    def test_new_corps_illisible(self):
        def check():
            r = self.run_task("new", "Titre", "Basse", "Suivi", "Moteur", str(self.dir / "absent.md"))
            self.assertEqual(r.returncode, 2)
            self.assertIn("corps illisible", r.stderr)
        self.check_all_forges(check)

    def test_report_refuse(self):
        def check():
            r = self.run_task("report", "42", self.body("rapport dans " + LOCAL_PATHS[0] + "\n"))
            self.assertEqual(r.returncode, 2)
            self.assertIn("chemin local", r.stderr)
            self.assertEqual(self.run_task("report", "42", str(self.dir / "absent.md")).returncode, 2)
        self.check_all_forges(check)

    def test_configuration_invalide(self):
        conf = self.repo / ".agents/project.conf"
        conf.write_text(CONF.format(forge="svn", repo="o/r", host="", assignee=""))
        self.assertIn("FORGE", self.run_task("show", "1").stderr)
        conf.write_text(CONF.format(forge="gitlab", repo="g/p", host="", assignee=""))
        self.assertIn("GITLAB_HOST", self.run_task("show", "1").stderr)
        conf.write_text(CONF.format(forge="github", repo="o/r", host="", assignee="").replace("STATUSES=(", "STATUSES=(\"x\" "))
        self.assertIn("STATUSES", self.run_task("show", "1").stderr)
        conf.unlink()
        self.assertIn("configuration introuvable", self.run_task("show", "1").stderr)
        self.assertNoCalls()

    def test_hors_depot_git(self):
        r = subprocess.run([BASH, str(TASK), "show", "1"], cwd=self.dir, env=self.env, capture_output=True, text=True)
        self.assertEqual(r.returncode, 2)
        self.assertIn("hors d'un dépôt git", r.stderr)

    def test_corps_propre_va_jusqu_a_la_forge(self):
        for forge in ("github", "gitlab"):
            with self.subTest(forge=forge):
                self.conf(forge=forge)
                r = self.run_task("new", "Titre", "Basse", "Suivi", "Moteur", self.body("voir docs/notes/x.md\n"))
                self.assertNotEqual(r.returncode, 0)
                self.assertTrue(self.log.exists())
                self.log.unlink()


class GithubTests(Base):
    forge = "github"

    def setUp(self):
        super().setUp()
        issue = {"kind": "Issue", "title": "Sujet", "body": "", "labels": ["domaine: Docs", "catégorie: Suivi", "agent"], "assignees": ["bob"],
                 "item": "ITEM42", "fields": {"Status": "En cours", "Priorité": "Haute", "Catégorie": "Suivi", "Domaine": "Docs"}}
        pr = {"kind": "PullRequest", "title": "feat: x", "body": "Closes #42\n", "labels": [], "assignees": [], "item": "", "fields": {}}
        self.state0 = {"fields": copy.deepcopy(GH_FIELDS), "types": ["Bug", "Feature", "Task"], "labels": [], "created_fields": [],
                       "issues": {"42": issue, "57": pr}}
        self.install_fake("gh", FAKE_GH, self.state0)

    def argv(self, *prefix):
        return [c for c in self.calls() if c[:len(prefix)] == list(prefix)]

    def test_new(self):
        r = self.run_task("new", "Titre", "Haute", "Bug", "Moteur", self.body("corps\n"), "agent")
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertIn("#7 https://github.com/o/r/issues/7", r.stdout)
        (create,) = self.argv("issue", "create")
        for expected in ("domaine: Moteur", "catégorie: Bug", "agent", "@me", "Bug"):
            self.assertIn(expected, create)
        self.assertIn("--type", create)
        edits = self.argv("project", "item-edit")
        self.assertEqual(len(edits), 4)  # Status, Priorité, Catégorie, Domaine
        self.assertIn("o0", sum(edits, []))  # Status « À faire »

    def test_new_assigne_par_defaut_et_surcharge(self):
        self.conf(forge="github", assignee="carol")
        self.run_task("new", "T", "Basse", "Suivi", "Docs")
        self.assertIn("carol", self.argv("issue", "create")[0])
        self.log.unlink()
        self.env["TASK_ASSIGNEE"] = "dave"
        self.run_task("new", "T", "Basse", "Suivi", "Docs")
        self.assertIn("dave", self.argv("issue", "create")[0])

    def test_new_sans_type_d_issue(self):
        self.state0["types"] = []
        self.install_fake("gh", FAKE_GH, self.state0)
        r = self.run_task("new", "T", "Basse", "Bug", "Docs")
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertNotIn("--type", self.argv("issue", "create")[0])

    def test_new_valeur_absente_du_projet_refusee_avant_creation(self):
        self.state0["fields"] = [f for f in self.state0["fields"] if f["name"] != "Domaine"]
        self.install_fake("gh", FAKE_GH, self.state0)
        r = self.run_task("new", "T", "Basse", "Bug", "Docs")
        self.assertEqual(r.returncode, 2)
        self.assertEqual(self.argv("issue", "create"), [])

    def test_set_domaine_echange_le_label(self):
        r = self.run_task("set", "42", "Domaine", "Moteur")
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertEqual(sorted(l for l in self.state()["issues"]["42"]["labels"] if l.startswith("domaine")), ["domaine: Moteur"])
        self.assertEqual(len(self.argv("project", "item-edit")), 1)

    def test_set_categorie_change_aussi_le_type(self):
        self.assertEqual(self.run_task("set", "42", "Catégorie", "Bug").returncode, 0)
        self.assertIn("catégorie: Bug", self.state()["issues"]["42"]["labels"])
        self.assertNotIn("catégorie: Suivi", self.state()["issues"]["42"]["labels"])
        edit = self.argv("issue", "edit")[0]
        self.assertEqual(edit[edit.index("--type") + 1], "Bug")

    def test_status_ajoute_au_projet_et_echeance(self):
        r = self.run_task("status", "57", "En revue")
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertEqual(len(self.argv("project", "item-add")), 1)
        self.assertEqual(self.run_task("set", "42", "Échéance", "2026-12-15").returncode, 0)
        self.assertIn("--date", self.argv("project", "item-edit")[-1])

    def test_show(self):
        r = self.run_task("show", "#42")
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertIn("Sujet", r.stdout)
        self.assertIn("Priorité : Haute", r.stdout)

    def test_pr_copie_les_champs(self):
        r = self.run_task("pr", "57", "42")
        self.assertEqual(r.returncode, 0, r.stderr)
        labels = self.state()["issues"]["57"]["labels"]
        for l in ("domaine: Docs", "catégorie: Suivi", "agent"):
            self.assertIn(l, labels)
        self.assertEqual(len(self.argv("project", "item-edit")), 4)
        self.assertTrue(any("o2" in c for c in self.argv("project", "item-edit")))  # En revue
        self.assertNotIn("ATTENTION", r.stderr)

    def test_pr_avertit_sans_closes_et_chemin_local(self):
        self.state0["issues"]["57"]["body"] = "rien, voir " + LOCAL_PATHS[1] + "\n"
        self.install_fake("gh", FAKE_GH, self.state0)
        r = self.run_task("pr", "57", "42")
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertIn("Closes #42", r.stderr)
        self.assertIn("chemin local", r.stderr)

    def test_pr_refuse_une_issue_incomplete(self):
        self.state0["issues"]["42"]["fields"].pop("Domaine")
        self.install_fake("gh", FAKE_GH, self.state0)
        self.assertEqual(self.run_task("pr", "57", "42").returncode, 2)
        self.assertEqual(self.argv("project", "item-edit"), [])

    def test_pr_refuse_les_mauvais_types(self):
        self.assertEqual(self.run_task("pr", "42", "42").returncode, 2)
        self.assertEqual(self.run_task("pr", "57", "57").returncode, 2)

    def test_report(self):
        r = self.run_task("report", "42", self.body("tout va bien\n"))
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertEqual(len(self.argv("issue", "comment")), 1)
        self.assertIn("rapport d'agent", self.argv("issue", "edit")[0])

    def test_sync_labels(self):
        r = self.run_task("sync-labels", "42", "57")
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertIn("traités : 2", r.stdout)
        self.assertIn("#57", r.stdout)  # la PR n'a ni champs ni labels : signalée
        r = self.run_task("sync-labels", "--all-open")
        self.assertIn("traités : 2", r.stdout)

    def test_setup_cree_le_manquant_et_est_idempotent(self):
        self.state0["fields"] = [f for f in self.state0["fields"] if f["name"] not in ("Domaine", "Échéance")]
        self.install_fake("gh", FAKE_GH, self.state0)
        r = self.run_task("setup")
        self.assertEqual(r.returncode, 0, r.stderr)
        labels = self.state()["labels"]
        for l in ("domaine: Moteur", "domaine: Docs", "catégorie: Bug", "catégorie: Suivi", "agent", "rapport d'agent", "bloqué", "décision requise"):
            self.assertIn(l, labels)
        self.assertEqual(self.state()["created_fields"], ["Domaine", "Échéance"])
        self.log.unlink()
        self.assertEqual(self.run_task("setup").returncode, 0)
        self.assertEqual(self.argv("label", "create"), [])

    def test_setup_signale_les_options_manquantes_de_status(self):
        self.state0["fields"][0]["options"] = [{"id": "x", "name": "Todo"}]
        self.install_fake("gh", FAKE_GH, self.state0)
        r = self.run_task("setup")
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertIn("champ Status", r.stderr)
        self.assertIn("En revue", r.stderr)


class GitlabTests(Base):
    forge = "gitlab"

    def setUp(self):
        super().setUp()
        self.state0 = {
            "labels": [], "notes": [],
            "issues": {"4": {"title": "Sujet", "state": "opened", "assignees": ["bob"], "description": "",
                             "labels": ["status::En cours", "priorité::Haute", "catégorie::Bug", "domaine::Docs", "agent"]}},
            "merge_requests": {"5": {"title": "feat: x", "state": "opened", "assignees": [], "description": "Closes #4\n", "labels": ["autre"]}},
        }
        self.install_fake("glab", FAKE_GLAB, self.state0)

    def put_state(self):
        self.install_fake("glab", FAKE_GLAB, self.state0)

    def test_new(self):
        r = self.run_task("new", "Titre", "Haute", "Bug", "Moteur", self.body("corps\n"), "agent")
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertIn("#5 https://gl.test/g/p/-/issues/5", r.stdout)
        i = self.state()["issues"]["5"]
        self.assertEqual(i["labels"], ["status::À faire", "priorité::Haute", "catégorie::Bug", "domaine::Moteur", "agent"])
        self.assertEqual(i["description"], "corps\n")
        argv = [c["argv"] for c in self.calls() if "-X" in c["argv"] and "POST" in c["argv"]][0]
        self.assertIn("gitlab.test", argv)  # --hostname
        self.assertTrue(any(x.startswith("projects/groupe%2Fsous%2Fprojet/") for x in argv))

    def test_new_assigne_par_defaut(self):
        self.conf(forge="gitlab", assignee="bob")
        self.run_task("new", "T", "Basse", "Suivi", "Docs")
        self.assertEqual(self.state()["issues"]["5"]["assignees"], ["bob"])

    def test_new_compte_inconnu(self):
        self.env["TASK_ASSIGNEE"] = "inconnu"
        self.assertEqual(self.run_task("new", "T", "Basse", "Suivi", "Docs").returncode, 2)
        self.assertNotIn("5", self.state()["issues"])

    def test_exclusivite_des_portees(self):
        self.state0["issues"]["4"]["labels"] = ["priorité::Basse", "priorité::Haute", "status::En cours", "perso"]
        self.put_state()
        r = self.run_task("set", "4", "Priorité", "Moyenne")
        self.assertEqual(r.returncode, 0, r.stderr)
        labels = self.state()["issues"]["4"]["labels"]
        self.assertEqual([l for l in labels if l.startswith("priorité::")], ["priorité::Moyenne"])
        self.assertIn("perso", labels)
        self.assertIn("status::En cours", labels)

    def test_status_termine_ferme_et_autre_statut_rouvre(self):
        self.assertEqual(self.run_task("status", "4", "Terminé").returncode, 0)
        i = self.state()["issues"]["4"]
        self.assertEqual(i["state"], "closed")
        self.assertEqual([l for l in i["labels"] if l.startswith("status::")], ["status::Terminé"])
        self.assertEqual(self.run_task("status", "4", "En cours").returncode, 0)
        i = self.state()["issues"]["4"]
        self.assertEqual(i["state"], "opened")
        self.assertEqual([l for l in i["labels"] if l.startswith("status::")], ["status::En cours"])

    def test_status_sur_une_mr_ne_ferme_pas(self):
        self.assertEqual(self.run_task("status", "!5", "Terminé").returncode, 0)
        mr = self.state()["merge_requests"]["5"]
        self.assertEqual(mr["state"], "opened")
        self.assertIn("status::Terminé", mr["labels"])
        self.assertIn("autre", mr["labels"])

    def test_echeance(self):
        self.assertEqual(self.run_task("set", "4", "Échéance", "2026-12-15").returncode, 0)
        self.assertEqual(self.state()["issues"]["4"]["due_date"], "2026-12-15")
        self.assertEqual(self.run_task("set", "!5", "Échéance", "2026-12-15").returncode, 2)

    def test_show_issue_et_mr(self):
        r = self.run_task("show", "4")
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertIn("Priorité : Haute", r.stdout)
        self.assertIn("Status : En cours", r.stdout)
        r = self.run_task("show", "!5")
        self.assertIn("MergeRequest", r.stdout)

    def test_pr_copie_les_labels_et_pose_en_revue(self):
        r = self.run_task("pr", "!5", "4")
        self.assertEqual(r.returncode, 0, r.stderr)
        mr = self.state()["merge_requests"]["5"]
        for l in ("autre", "priorité::Haute", "catégorie::Bug", "domaine::Docs", "status::En revue", "agent"):
            self.assertIn(l, mr["labels"])
        self.assertEqual(mr["assignees"], ["bob"])
        self.assertIn("status::En revue", self.state()["issues"]["4"]["labels"])
        self.assertNotIn("status::En cours", self.state()["issues"]["4"]["labels"])
        self.assertNotIn("ATTENTION", r.stderr)
        self.assertEqual(self.run_task("pr", "5", "4").returncode, 0)  # sans le « ! »

    def test_pr_avertit(self):
        self.state0["merge_requests"]["5"]["description"] = "voir " + LOCAL_PATHS[0] + "\n"
        self.put_state()
        r = self.run_task("pr", "5", "4")
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertIn("Closes #4", r.stderr)
        self.assertIn("chemin local", r.stderr)

    def test_pr_refuse_une_issue_incomplete(self):
        self.state0["issues"]["4"]["labels"] = ["status::En cours"]
        self.put_state()
        r = self.run_task("pr", "5", "4")
        self.assertEqual(r.returncode, 2)
        self.assertEqual([c for c in self.calls() if "PUT" in c["argv"]], [])

    def test_report(self):
        r = self.run_task("report", "4", self.body("tout va bien\n"))
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertEqual(self.state()["notes"], [["4", "tout va bien\n"]])
        self.assertIn("rapport d'agent", self.state()["issues"]["4"]["labels"])
        self.assertIn("status::En cours", self.state()["issues"]["4"]["labels"])

    def test_setup_cree_les_labels_et_est_idempotent(self):
        r = self.run_task("setup")
        self.assertEqual(r.returncode, 0, r.stderr)
        labels = self.state()["labels"]
        for l in ("status::À faire", "status::Terminé", "priorité::Urgente", "catégorie::Suivi", "domaine::Moteur", "agent", "rapport d'agent", "bloqué", "décision requise"):
            self.assertIn(l, labels)
        self.assertEqual(len(labels), 4 + 4 + 4 + 2 + 4)
        self.assertIn("Tableau", r.stdout)
        self.log.unlink()
        self.assertEqual(self.run_task("setup").returncode, 0)
        self.assertEqual([c for c in self.calls() if "POST" in c["argv"]], [])

    def test_sync_labels_signale_et_ferme(self):
        self.state0["issues"]["6"] = {"title": "Fermée", "state": "closed", "assignees": [], "description": "",
                                      "labels": ["status::En cours", "priorité::Haute", "catégorie::Bug", "domaine::Docs"]}
        self.state0["issues"]["7"] = {"title": "Double", "state": "opened", "assignees": [], "description": "",
                                      "labels": ["status::À faire", "priorité::Haute", "priorité::Basse", "catégorie::Bug"]}
        self.put_state()
        r = self.run_task("sync-labels", "--all-open")
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertIn("#7 :", r.stdout)
        self.assertIn("domaine", r.stdout)
        self.assertIn("plusieurs valeurs priorité", r.stdout)
        self.assertIn("!5 :", r.stdout)  # la MR n'a aucune portée
        self.assertNotIn("#4", r.stdout)
        # --all-open ne regarde que les issues ouvertes ; une issue fermée se corrige par son numéro
        r = self.run_task("sync-labels", "6")
        self.assertEqual(r.returncode, 0, r.stderr)
        self.assertIn("status::Terminé", self.state()["issues"]["6"]["labels"])
        self.assertNotIn("status::En cours", self.state()["issues"]["6"]["labels"])


if __name__ == "__main__":
    unittest.main()
