#!/usr/bin/env python3
"""Index des AGENTS.md de dossier.

Sans argument : régénère `INDEX.md` depuis le frontmatter `description` de chaque AGENTS.md.
`--check` : code 1 si un index n'a pas de description ou de `CLAUDE.md` (`@AGENTS.md`), si `INDEX.md` est
périmé ou si un chemin cité entre accents graves n'existe pas. Lancé par `.githooks/pre-commit` et par
`scripts/tests/test_agents_index.py` (à brancher aussi sur la CI du projet). Aucune dépendance : `python3 -I -B` suffit.
"""
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
GENERATED = ("<!-- Généré par `python3 -I -B scripts/agents_index.py` (hook `.githooks/pre-commit`) depuis le "
             "frontmatter `description` de chaque AGENTS.md. Ne pas éditer. -->")
# Absolus, API (`@…`), gabarits (`<id>`, `{x}`, `*`), symboles (`a::b`), URL et variables ne sont pas des chemins.
IGNORED = re.compile(r"^[/@~$]|[*<>{}:]|\[[^\]]*-|://")


def discovered(root: Path = ROOT) -> list[str]:
    """Dossiers de chaque AGENTS.md connu de Git (suivi ou non ignoré), racine exclue."""
    listing = subprocess.run(["git", "ls-files", "--cached", "--others", "--exclude-standard"],
                             cwd=root, capture_output=True, text=True, check=True).stdout.splitlines()
    return sorted(str(Path(p).parent) for p in listing
                  if Path(p).name == "AGENTS.md" and Path(p).parent != Path(".") and (root / p).is_file())


def description(text: str) -> str:
    """Champ `description` d'un frontmatter `---` (une ligne, guillemets facultatifs), sinon chaîne vide."""
    lines = text.split("\n")
    if lines[0] != "---" or "---" not in lines[1:]:
        return ""
    for line in lines[1:lines.index("---", 1)]:
        key, sep, value = line.partition(":")
        if sep and key.strip() == "description":
            value = value.strip()
            if len(value) >= 2 and value[0] == value[-1] and value[0] in "\"'":
                value = value[1:-1]
            return value.strip()
    return ""


def render(root: Path = ROOT) -> str:
    entries = [f"- `{f}/AGENTS.md` : {description((root / f / 'AGENTS.md').read_text())}" for f in discovered(root)]
    return "\n".join(["# Index des AGENTS.md", "", GENERATED, "", *entries]) + "\n"


def cited_paths(markdown: str) -> list[str]:
    """Mots qui contiennent un `/` dans les passages entre accents graves sur une ligne."""
    tokens = [t for span in re.findall(r"`([^`\n]+)`", markdown) for t in span.split()]
    return [t for t in tokens if "/" in t and not IGNORED.search(t)]


def ignored(root: Path, path: Path) -> bool:
    """Chemin ignoré par Git (sortie de construction, fichier généré) : cité à bon droit."""
    # un motif de dossier (`/engine/target/`) ne s'applique à un chemin absent qu'avec la barre finale
    return any(subprocess.run(["git", "check-ignore", "-q", str(path) + end], cwd=root).returncode == 0
               for end in ("", "/"))


def missing_paths(root: Path, folder: str) -> list[str]:
    base = root / folder
    bases = [base, *[p for p in base.parents if p.is_relative_to(root)]]
    exists = lambda t: any((b / t).exists() or ignored(root, b / t) for b in bases)
    # ponytail: seul un mot dont le premier segment existe est un chemin du dépôt (`origin/main`, `Support/x.json`
    # n'en sont pas) ; les noms seuls (`state.json`) ne sont pas contrôlés : fichiers d'exécution, trop de bruit.
    return [t for t in cited_paths((base / "AGENTS.md").read_text())
            if any((b / t.split("/")[0]).exists() for b in bases) and not exists(t)]


def check(root: Path = ROOT) -> list[str]:
    errors = []
    pointer = lambda f: (root / f / "CLAUDE.md").is_file() and (root / f / "CLAUDE.md").read_text().strip() == "@AGENTS.md"
    if not pointer("."):
        errors.append("CLAUDE.md : doit contenir @AGENTS.md")
    for folder in discovered(root):
        if not description((root / folder / "AGENTS.md").read_text()):
            errors.append(f"{folder}/AGENTS.md : frontmatter `description` manquant")
        if not pointer(folder):
            errors.append(f"{folder}/CLAUDE.md : absent ou différent de @AGENTS.md")
    for folder in [".", *discovered(root)]:
        errors += [f"{folder}/AGENTS.md : chemin cité introuvable `{p}`" for p in missing_paths(root, folder)]
    index = root / "INDEX.md"
    if not index.is_file() or index.read_text() != render(root):
        errors.append("INDEX.md périmé : lancer `python3 -I -B scripts/agents_index.py`")
    return errors


if __name__ == "__main__":
    if sys.argv[1:] == ["--check"]:
        if errors := check():
            print("\n".join(errors), file=sys.stderr)
            sys.exit(1)
        print(f"index des AGENTS.md : {len(discovered())} dossiers, à jour")
    elif sys.argv[1:]:
        sys.exit("usage: python3 -I -B scripts/agents_index.py [--check]")
    else:
        (ROOT / "INDEX.md").write_text(render())
        print(f"INDEX.md : {len(discovered())} index")
