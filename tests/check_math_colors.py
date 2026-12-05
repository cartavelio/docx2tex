"""Exercise isolated math colors through the default mapping loader and generator."""

import argparse
import json
import os
from pathlib import Path
import subprocess

SOURCE = r'''<hub xmlns="http://docbook.org/ns/docbook"
xml:base="file:///synthetic/math.docx" xml:lang="en"><info/>
<para>Equation sentinel <inlineequation><?mml2tex \textcolor{color-009900}{x}?></inlineequation>.</para>
<para>Multiline sentinel <inlineequation><?mml2tex \textcolor{color-AB12CD}{
y
} + \textcolor{red}{z}?></inlineequation>.</para></hub>'''


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--mapping", type=Path)
    args = parser.parse_args()
    root = Path(__file__).resolve().parents[1]
    output = args.output.resolve()
    output.mkdir(parents=True, exist_ok=False)
    (output / "source.xml").write_text(SOURCE)
    environment = os.environ.copy()
    environment.update({
        "PROJECT_DIR": str(root), "SAXON_JAR": str(root / "calabash/saxon/saxon10he.jar"),
        "HEAP": "512m",
    })
    saxon = [
        "java", "-Xmx512m", "-cp",
        f"{root}/calabash/saxon/saxon10he.jar:{root}/calabash/distro/lib/*",
        f"-Dxml.catalog.files={root}/xmlcatalog/catalog.xml",
        "net.sf.saxon.Transform", "-r:org.xmlresolver.Resolver",
    ]
    mapping = args.mapping.resolve() if args.mapping else root / "conf/conf.xml"
    commands = [
        ("load", ["bash", str(root / "calabash/calabash.sh"), "-o",
                  f"result={output}/loaded.xml", str(root / "xml2tex/xpl/load-config.xpl"),
                  "href=" + mapping.as_uri(), "collect-all-xsl=yes"]),
        ("generate", saxon + [f"-s:{output}/loaded.xml", f"-xsl:{root}/xml2tex/xsl/xml2tex.xsl",
                             f"-o:{output}/generated.xsl", "table-model=htmltabs"]),
        ("execute", saxon + [f"-s:{output}/source.xml", f"-xsl:{output}/generated.xsl",
                            f"-o:{output}/output.tex", "-im:xml2tex", "table-model=htmltabs"]),
    ]
    for stage, command in commands:
        result = subprocess.run(command, cwd=output, env=environment,
                                capture_output=True, text=True, timeout=40)
        (output / (stage + ".log")).write_text(result.stdout + result.stderr)
        assert result.returncode == 0, (stage, result.stderr)
    tex = (output / "output.tex").read_text()
    for expected in (
        r"\definecolor{color-009900}{rgb}{0,0.6,0}",
        r"\definecolor{color-AB12CD}{rgb}{0.67,0.07,0.8}",
        r"\definecolor{red}{rgb}{1,0,0}",
        r"\textcolor{color-009900}{x}", r"\textcolor{color-AB12CD}", r"\textcolor{red}{z}",
    ):
        assert expected in tex, expected
    (output / "results.json").write_text(json.dumps({
        "passed": "default mapping, isolated hex, multiline and named math colors",
    }, indent=2) + "\n")
    print("PASS default mapping: isolated hexadecimal, multiline and named math colors")


if __name__ == "__main__":
    main()
