"""Makes a small PDF and a small EPUB to try the app with: plain files, written from scratch."""
import sys
import zipfile
import zlib

OUT = sys.argv[1]


def pdf(path, pages=8):
    objects = []

    def add(body):
        objects.append(body)
        return len(objects)

    font = add(b'<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>')
    pages_id = len(objects) + 1 + pages * 2
    kids = []
    for n in range(1, pages + 1):
        lines = ['BT /F1 28 Tf 60 720 Td (Chapter %d) Tj ET' % n]
        y = 670
        for k in range(1, 26):
            word = 'fox' if k % 5 == 0 else 'dog'
            lines.append('BT /F1 13 Tf 60 %d Td (Page %d line %d. The quick brown %s jumps over the lazy cat.) Tj ET' % (y, n, k, word))
            y -= 22
        stream = '\n'.join(lines).encode('latin-1')
        content = add(b'<< /Length %d >>\nstream\n' % len(stream) + stream + b'\nendstream')
        page = add(('<< /Type /Page /Parent %d 0 R /MediaBox [0 0 595 842] /Contents %d 0 R '
                    '/Resources << /Font << /F1 %d 0 R >> >> >>' % (pages_id, content, font)).encode())
        kids.append(page)
    assert len(objects) + 1 == pages_id
    add(('<< /Type /Pages /Count %d /Kids [%s] >>' % (pages, ' '.join('%d 0 R' % k for k in kids))).encode())
    catalog = add(('<< /Type /Catalog /Pages %d 0 R >>' % pages_id).encode())
    out = bytearray(b'%PDF-1.4\n')
    offsets = []
    for i, body in enumerate(objects, 1):
        offsets.append(len(out))
        out += b'%d 0 obj\n' % i + body + b'\nendobj\n'
    xref = len(out)
    out += b'xref\n0 %d\n' % (len(objects) + 1)
    out += b'0000000000 65535 f \n'
    for o in offsets:
        out += b'%010d 00000 n \n' % o
    out += ('trailer\n<< /Size %d /Root %d 0 R >>\nstartxref\n%d\n%%%%EOF\n' % (len(objects) + 1, catalog, xref)).encode()
    open(path, 'wb').write(out)


def epub(path, chapters=8):
    container = '''<?xml version="1.0" encoding="UTF-8"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
  <rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles>
</container>'''
    items = '\n'.join('<item id="c%d" href="chapter%d.xhtml" media-type="application/xhtml+xml"/>' % (i, i)
                      for i in range(1, chapters + 1))
    spine = '\n'.join('<itemref idref="c%d"/>' % i for i in range(1, chapters + 1))
    opf = '''<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="id">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:identifier id="id">urn:uuid:aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee</dc:identifier>
    <dc:title>Trial Novel</dc:title>
    <dc:language>en</dc:language>
    <meta property="dcterms:modified">2026-01-01T00:00:00Z</meta>
  </metadata>
  <manifest>
    <item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>
    %s
  </manifest>
  <spine>
    %s
  </spine>
</package>''' % (items, spine)
    nav = '''<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops">
<head><title>Contents</title></head>
<body><nav epub:type="toc"><ol>
%s
</ol></nav></body></html>''' % '\n'.join('<li><a href="chapter%d.xhtml">Chapter %d</a></li>' % (i, i) for i in range(1, chapters + 1))
    with zipfile.ZipFile(path, 'w') as z:
        z.writestr(zipfile.ZipInfo('mimetype'), 'application/epub+zip', compress_type=zipfile.ZIP_STORED)
        z.writestr('META-INF/container.xml', container, zipfile.ZIP_DEFLATED)
        z.writestr('OEBPS/content.opf', opf, zipfile.ZIP_DEFLATED)
        z.writestr('OEBPS/nav.xhtml', nav, zipfile.ZIP_DEFLATED)
        for i in range(1, chapters + 1):
            paragraphs = '\n'.join(
                '<p>Chapter %d, paragraph %d. %s</p>' % (i, k, ('The quick brown fox jumps over the lazy dog. ' * 9))
                for k in range(1, 31))
            z.writestr('OEBPS/chapter%d.xhtml' % i, '''<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml"><head><title>Chapter %d</title></head>
<body><h1>Chapter %d</h1>
%s
</body></html>''' % (i, i, paragraphs), zipfile.ZIP_DEFLATED)


pdf(OUT + '/trial-book.pdf')
epub(OUT + '/trial-novel.epub')
print('made')
