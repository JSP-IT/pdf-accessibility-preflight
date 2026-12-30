package fi.jspit.pdfpreflight;

import java.io.InputStream;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * The two things this tool reads from XMP metadata.
 *
 * @param title the first text of dc:title, or null
 * @param pdfUaPart the number of the PDF/UA part that the file claims, or null
 */
record Xmp(String title, String pdfUaPart) {
    private static final String RDF = "http://www.w3.org/1999/02/22-rdf-syntax-ns#";
    private static final String DC = "http://purl.org/dc/elements/1.1/";
    private static final String UA = "http://www.aiim.org/pdfua/ns/id/";
    private static final int MAX_EVENTS = 200_000;

    /** Reads XML without document type definitions, entities or anything outside the stream. */
    static Xmp read(InputStream in) throws XMLStreamException {
        XMLInputFactory factory = XMLInputFactory.newDefaultFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        factory.setProperty(XMLInputFactory.IS_COALESCING, false);
        factory.setXMLResolver((publicId, systemId, baseUri, namespace) -> {
            throw new XMLStreamException("Nothing outside the document is read");
        });
        XMLStreamReader xml = factory.createXMLStreamReader(in);
        try {
            StringBuilder title = null;
            String part = null;
            StringBuilder text = null;
            boolean inTitle = false;
            boolean inPart = false;
            boolean titleDone = false;
            for (int events = 0; xml.hasNext(); events++) {
                if (events > MAX_EVENTS) throw new XMLStreamException("Too much metadata");
                switch (xml.next()) {
                    case XMLStreamConstants.START_ELEMENT -> {
                        if (is(xml, DC, "title") && title == null) {
                            inTitle = true;
                            title = new StringBuilder();
                        } else if (is(xml, UA, "part")) {
                            inPart = true;
                            text = new StringBuilder();
                        } else if (is(xml, RDF, "Description")) {
                            // Both properties can also be written as attributes.
                            String attribute = xml.getAttributeValue(UA, "part");
                            if (attribute != null) part = attribute;
                            attribute = xml.getAttributeValue(DC, "title");
                            if (attribute != null && title == null) {
                                title = new StringBuilder(attribute);
                                titleDone = true;
                            }
                        }
                    }
                    case XMLStreamConstants.CHARACTERS, XMLStreamConstants.CDATA -> {
                        if (inTitle && !titleDone && title.length() < 2_000) title.append(xml.getText());
                        if (inPart && text.length() < 100) text.append(xml.getText());
                    }
                    case XMLStreamConstants.END_ELEMENT -> {
                        // The first language that has a text is enough.
                        if (inTitle && is(xml, RDF, "li") && !Text.blank(title.toString())) titleDone = true;
                        if (is(xml, DC, "title")) {
                            inTitle = false;
                            titleDone = true;
                        }
                        if (is(xml, UA, "part") && inPart) {
                            inPart = false;
                            part = text.toString();
                        }
                    }
                    default -> { }
                }
            }
            String found = title == null || Text.blank(title.toString()) ? null : title.toString().strip();
            return new Xmp(found, Text.blank(part) ? null : part.strip());
        } finally {
            xml.close();
        }
    }

    private static boolean is(XMLStreamReader xml, String namespace, String name) {
        return name.equals(xml.getLocalName()) && namespace.equals(xml.getNamespaceURI());
    }
}
