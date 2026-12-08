#!/usr/bin/env python3
"""scripts/agents_index.py : frontmatter, chemins cités, contrôle d'un dépôt jetable, état réel du dépôt,
et .githooks/pre-commit (régénère INDEX.md seulement quand un AGENTS.md entre dans le commit)."""
import importlib.util
from pathlib import Path
import subprocess
import tempfile
import unittest

REPO = Path(__file__).resolve().parents[2]
spec = importlib.util.spec_from_file_location("agents_index", REPO / "scripts/agents_index.py")
ai = importlib.util.module_from_spec(spec)
spec.loader.exec_module(ai)


def git(root, *args):
    subprocess.run(["git", "-C", str(root), *args], check=True, capture_output=True)


class FrontmatterTests(unittest.TestCase):
    def test_description(self):
        self.assertEqual(ai.description('---\ndescription: "A : b"\n---\n# x\n'), "A : b")
        self.assertEqual(ai.description("---\nname: n\ndescription: simple\n---\n"), "simple")
        self.assertEqual(ai.description("---\ndescription: 'quotes'\n---\n"), "quotes")

    def test_sans_frontmatter_ou_sans_champ(self):
        self.assertEqual(ai.description("# Titre\ndescription: x\n"), "")
        self.assertEqual(ai.description("---\ndescription: jamais fermé\n"), "")
        self.assertEqual(ai.description("---\nname: n\n---\n"), "")
        self.assertEqual(ai.description('---\ndescription: ""\n---\n'), "")


class CitedPathsTests(unittest.TestCase):
    def test_extraction(self):
        sample = ("`scripts/heavy.sh cargo test` `state.json` `/Library` `~/Library/x` `$TMPDIR/a` `a::b/c` "
                  "`Integrations/<id>.token` `https://x/y` `app/*.xcodeproj` `docs/notes/driver.md`")
        self.assertEqual(ai.cited_paths(sample), ["scripts/heavy.sh", "docs/notes/driver.md"])


class TempRepoTests(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory(prefix="agents-index-")
        self.addCleanup(folder.cleanup)
        self.root = Path(folder.name)
        git(self.root, "init", "-q")
        (self.root / ".gitignore").write_text("/build/\n")
        (self.root / "CLAUDE.md").write_text("@AGENTS.md\n")
        (self.root / "AGENTS.md").write_text("Racine : `zone/AGENTS.md`, `build/x`.\n")
        (self.root / "zone").mkdir()
        (self.root / "zone/CLAUDE.md").write_text("@AGENTS.md\n")
        (self.root / "zone/AGENTS.md").write_text('---\ndescription: "Zone."\n---\n`zone/a.txt` `a.txt` `origin/main`\n')
        (self.root / "zone/a.txt").write_text("")
        (self.root / "INDEX.md").write_text(ai.render(self.root))

    def test_depot_conforme(self):
        self.assertEqual(ai.check(self.root), [])
        self.assertIn("- `zone/AGENTS.md` : Zone.", ai.render(self.root))

    def test_erreurs(self):
        (self.root / "zone/AGENTS.md").write_text("pas de frontmatter `zone/absent.md`\n")
        (self.root / "zone/CLAUDE.md").unlink()
        errors = ai.check(self.root)
        self.assertIn("zone/AGENTS.md : frontmatter `description` manquant", errors)
        self.assertIn("zone/CLAUDE.md : absent ou différent de @AGENTS.md", errors)
        self.assertIn("zone/AGENTS.md : chemin cité introuvable `zone/absent.md`", errors)
        self.assertTrue(any(e.startswith("INDEX.md périmé") for e in errors))

    def test_pointeur_racine(self):
        (self.root / "CLAUDE.md").write_text("autre\n")
        self.assertIn("CLAUDE.md : doit contenir @AGENTS.md", ai.check(self.root))

    def test_hook_regenere_index(self):
        hook = REPO / ".githooks/pre-commit"
        scripts = self.root / "scripts"
        scripts.mkdir()
        (scripts / "agents_index.py").write_text((REPO / "scripts/agents_index.py").read_text())
        git(self.root, "add", "-A")
        git(self.root, "-c", "user.name=t", "-c", "user.email=t@t", "commit", "-qm", "init")
        (self.root / "INDEX.md").write_text("périmé\n")
        git(self.root, "add", "INDEX.md")
        # aucun AGENTS.md dans le commit : le hook ne touche à rien
        subprocess.run([str(hook)], cwd=self.root, check=True)
        self.assertEqual((self.root / "INDEX.md").read_text(), "périmé\n")
        (self.root / "zone/AGENTS.md").write_text('---\ndescription: "Nouvelle."\n---\n')
        git(self.root, "add", "zone/AGENTS.md")
        subprocess.run([str(hook)], cwd=self.root, check=True)
        self.assertIn("Nouvelle.", (self.root / "INDEX.md").read_text())
        staged = subprocess.run(["git", "-C", str(self.root), "diff", "--cached", "--name-only"],
                                capture_output=True, text=True, check=True).stdout.split()
        self.assertIn("INDEX.md", staged)


class RepositoryTests(unittest.TestCase):
    def test_index_du_depot_a_jour(self):
        if not (REPO / ".git").exists():
            self.skipTest("pas un dépôt git (le modèle avant application)")
        self.assertEqual(ai.check(), [])


if __name__ == "__main__":
    unittest.main()
