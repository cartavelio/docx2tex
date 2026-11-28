// Original CC0 synthetic DOCX inputs; this check uses only Kotlin/JVM and JDK APIs.
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.w3c.dom.Node

private const val W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
private const val R = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
private const val REL = "http://schemas.openxmlformats.org/package/2006/relationships"
private const val DB = "http://docbook.org/ns/docbook"
private const val MATH = "http://www.w3.org/1998/Math/MathML"

// Authored oracle: names contradict the real note kinds, both IDs are 7,
// and every saved, unstyled field result is the literal 1.
private val links = linkedMapOf(
    "foot" to Pair("endnotemark", "FootnoteReference"),
    "end" to Pair("footnotemark", "EndnoteReference"),
    "repeat-foot" to Pair("endnotemark", "FootnoteReference"),
    "repeat-end" to Pair("footnotemark", "EndnoteReference"),
    "simple-foot" to Pair("endnotemark", "FootnoteReference"),
    "simple-end" to Pair("footnotemark", "EndnoteReference"),
    "position" to Pair("endnotemark", ""),
    "page" to Pair("endnotemark", "page"),
    "ref" to Pair("endnotemark", ""),
    "literal" to Pair("endnotemark", ""),
)

private fun run(text: String) = """<w:r><w:t xml:space="preserve">$text</w:t></w:r>"""

private fun field(label: String, target: String, kind: String = "NOTEREF", simple: Boolean = false, switch: String = ""): String {
    val instruction = "$kind $target $switch"
    val body = if (simple) {
        """<w:fldSimple w:instr="$instruction">${run("1")}</w:fldSimple>"""
    } else {
        """<w:r><w:fldChar w:fldCharType="begin"/></w:r><w:r><w:instrText xml:space="preserve"> $instruction </w:instrText></w:r><w:r><w:fldChar w:fldCharType="separate"/></w:r>${run("1")}<w:r><w:fldChar w:fldCharType="end"/></w:r>"""
    }
    return "<w:p>${run("$label: ")}$body</w:p>"
}

private fun makeFixture(destination: Path, equation: Boolean) {
    var body = """<w:p>${run("Synthetic notes: ")}<w:bookmarkStart w:id="10" w:name="endnotemark"/><w:r><w:footnoteReference w:id="7"/></w:r><w:bookmarkEnd w:id="10"/><w:bookmarkStart w:id="11" w:name="footnotemark"/><w:r><w:endnoteReference w:id="7"/></w:r><w:bookmarkEnd w:id="11"/></w:p>"""
    for ((label, target) in links.entries.take(6)) {
        body += field(label, target.first, simple = label.startsWith("simple-"))
    }
    body += field("position", "endnotemark", switch = "\\p")
    body += field("page", "endnotemark", kind = "PAGEREF")
    body += field("ref", "endnotemark", kind = "REF")
    body += """<w:p>${run("literal: ")}<w:hyperlink w:anchor="endnotemark">${run("1")}</w:hyperlink></w:p>"""
    if (equation) {
        body += """<w:p>${run("equation-probe: ")}<m:oMath xmlns:m="http://schemas.openxmlformats.org/officeDocument/2006/math"><m:sSup><m:e><m:r><m:t>x</m:t></m:r></m:e><m:sup><m:r><m:t>2</m:t></m:r></m:sup></m:sSup></m:oMath></w:p>"""
    }
    val types = listOf("document" to "document.main", "styles" to "styles", "settings" to "settings", "fontTable" to "fontTable", "footnotes" to "footnotes", "endnotes" to "endnotes")
    val overrides = types.joinToString("") { (name, kind) -> """<Override PartName="/word/$name.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.$kind+xml"/>""" }
    val relationships = listOf("styles", "footnotes", "endnotes", "settings", "fontTable").mapIndexed { i, name ->
        """<Relationship Id="rId${i + 1}" Type="$R/$name" Target="$name.xml"/>"""
    }.joinToString("")
    val parts = linkedMapOf(
        "[Content_Types].xml" to """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/>$overrides</Types>""",
        "_rels/.rels" to """<Relationships xmlns="$REL"><Relationship Id="rId1" Type="$R/officeDocument" Target="word/document.xml"/></Relationships>""",
        "word/document.xml" to """<w:document xmlns:w="$W" xmlns:r="$R"><w:body>$body<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440" w:header="708" w:footer="708" w:gutter="0"/></w:sectPr></w:body></w:document>""",
        "word/_rels/document.xml.rels" to """<Relationships xmlns="$REL">$relationships</Relationships>""",
        "word/styles.xml" to """<w:styles xmlns:w="$W"><w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/></w:style></w:styles>""",
        "word/settings.xml" to """<w:settings xmlns:w="$W"><w:compat/></w:settings>""",
        "word/fontTable.xml" to """<w:fonts xmlns:w="$W"/>""",
    )
    for (name in listOf("footnote", "endnote")) {
        parts["word/${name}s.xml"] = """<w:${name}s xmlns:w="$W"><w:$name w:id="7"><w:p><w:r><w:${name}Ref/></w:r>${run("Synthetic $name body.")}</w:p></w:$name></w:${name}s>"""
    }
    ZipOutputStream(Files.newOutputStream(destination)).use { zip ->
        for ((name, content) in parts) {
            zip.putNextEntry(ZipEntry(name))
            zip.write(("""<?xml version="1.0" encoding="UTF-8"?>""" + content).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }
}

private fun Node.children(): List<Node> = (0 until childNodes.length).map { childNodes.item(it) }
private fun Element.direct(name: String): List<Element> = children().filterIsInstance<Element>().filter { it.namespaceURI == DB && it.localName == name }
private fun Element.desc(name: String, namespace: String = DB): List<Element> = getElementsByTagNameNS(namespace, name).let { nodes -> (0 until nodes.length).map { nodes.item(it) as Element } }
private fun Node.text(): String = when (nodeType) {
    Node.TEXT_NODE, Node.CDATA_SECTION_NODE, Node.PROCESSING_INSTRUCTION_NODE -> nodeValue
    else -> children().joinToString("") { it.text() }
}

private fun readXml(path: Path): Element = DocumentBuilderFactory.newInstance().apply {
    isNamespaceAware = true
    setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
    setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "")
    setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "")
}.newDocumentBuilder().parse(path.toFile()).documentElement

private fun checkOutputs(case: Path, stem: String, equation: Boolean) {
    val files = case.toFile().walkTopDown().filter { it.isFile }.toList()
    check(files.none { it.name.endsWith(".ERROR.xml") }) { "Recovered pipeline error artifact" }
    check("[FATAL ERROR]" !in Files.readString(case.resolve("$stem.d2t.log")))
    val rawFiles = case.resolve("$stem.debug/docx2hub/$stem").toFile().listFiles()!!.filter { it.name.startsWith("24") && it.extension == "xml" }
    check(rawFiles.size == 1) { rawFiles }
    val raw = readXml(rawFiles.single().toPath())
    val hub = readXml(case.resolve("$stem.xml"))
    check(listOf(raw, hub).all { it.namespaceURI == DB && it.localName == "hub" })
    val tex = Files.readString(case.resolve("$stem.tex"))
    check("\\begin{document}" in tex && "\\end{document}" in tex)
    val notes = hub.desc("footnote")
    check(notes.size == 2)
    val labels = notes.associate { note ->
        val anchor = note.direct("anchor").single()
        val name = anchor.getAttributeNS(XMLConstants.XML_NS_URI, "id")
        val label = Regex("""\\label\{([^}]+)\}""").find(anchor.text())!!.groupValues[1]
        val kind = if (name == "footnotemark") "endnote" else "footnote"
        check(note.getAttribute("role") == if (kind == "endnote") "endnote" else "")
        check("Synthetic $kind body." in note.text())
        name to label
    }
    check(labels.keys == setOf("endnotemark", "footnotemark") && labels.values.toSet().size == 2)
    val paragraphs = listOf(raw, hub).map { doc -> doc.desc("para").associateBy { it.text().substringBefore(": ") } }
    for ((label, expected) in links) {
        val (target, role) = expected
        val rawPara = paragraphs[0].getValue(label)
        val finalPara = paragraphs[1].getValue(label)
        check(rawPara.text().trim() == "$label: 1") { label }
        for (para in listOf(rawPara, finalPara)) {
            val link = para.direct("link").single()
            check(link.getAttribute("linkend") == target && link.getAttribute("role") == role) { label }
        }
        check(rawPara.direct("link").single().text() == "1")
        val reference = if (label == "page") "\\pageref{${labels.getValue(target)}}" else "\\hyperref[${labels.getValue(target)}]{1}"
        val line = tex.lineSequence().single { it.startsWith("$label: ") }
        check(reference in line) { "$label: $line" }
    }
    val maths = hub.desc("math", MATH)
    val mathStages = files.filter { it.name == "20.mml2tex.xml" }
    if (equation) {
        check(maths.size == 1 && mathStages.size == 1)
        val power = maths.single().desc("msup", MATH).single()
        check(power.desc("mi", MATH).single().text() == "x" && power.desc("mn", MATH).single().text() == "2")
        val primary = readXml(mathStages.single().toPath())
        check(primary.desc("math", MATH).isEmpty())
        fun processingInstructions(node: Node): List<String> = node.children().flatMap { child ->
            if (child.nodeType == Node.PROCESSING_INSTRUCTION_NODE && child.nodeName == "mml2tex") listOf(child.nodeValue) else processingInstructions(child)
        }
        check(processingInstructions(primary) == listOf("x^{2}"))
        check("equation-probe: \$x^{2}\$" in tex)
    } else {
        check(maths.isEmpty() && mathStages.isEmpty() && "equation-probe:" !in tex)
    }
}

private fun capture(vararg command: String): String {
    val process = ProcessBuilder(*command).redirectErrorStream(true).start()
    val text = process.inputStream.bufferedReader().readText()
    check(process.waitFor() == 0) { text }
    return text
}

fun main(args: Array<String>) {
    val repo = Path.of(args[0])
    val output = Path.of(args[1])
    val submodules = capture("git", "-C", repo.toString(), "submodule", "status", "--recursive")
    Files.writeString(output.resolve("submodules.txt"), submodules)
    check(submodules.isNotBlank() && submodules.lineSequence().filter { it.isNotBlank() }.all { it.startsWith(" ") }) { submodules }
    val head = capture("git", "-C", repo.toString(), "rev-parse", "HEAD").trim()
    Files.writeString(output.resolve("runtime.txt"), capture("java", "-version"))
    for (equation in listOf(false, true)) {
        val stem = if (equation) "notes-equation" else "notes"
        val fixture = output.resolve("$stem.docx")
        makeFixture(fixture, equation)
        val case = Files.createDirectory(output.resolve(stem))
        val command = listOf(repo.resolve("d2t").toString(), "-d", "-o", case.toString(), fixture.toString())
        val builder = ProcessBuilder(command).directory(case.toFile()).redirectErrorStream(true).redirectOutput(case.resolve("console.log").toFile())
        builder.environment()["SAXON_JAR"] = repo.resolve("calabash/saxon/saxon10he.jar").toString()
        builder.environment()["SYSPROPS"] = "-Duser.home=$case"
        val process = builder.start()
        if (!process.waitFor(600, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            error("d2t timed out: $stem")
        }
        check(process.exitValue() == 0) { "d2t failed: $stem; see ${case.resolve("console.log")}" }
        checkOutputs(case, stem, equation)
        println("PASS: $stem normal d2t, note kinds/links/controls and native math")
    }
    Files.writeString(output.resolve("result.json"), """{"head":"$head","cases_passed":2}""" + "\n")
}
