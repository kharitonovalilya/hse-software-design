package vyshbuild.analysis.check;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;
import vyshbuild.analysis.BuildCheck;
import vyshbuild.analysis.CheckOutcome;
import vyshbuild.analysis.ProjectContext;
import vyshbuild.domain.CheckCode;
import vyshbuild.domain.CheckStatus;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Objects;

@Component
@Order(3)
public class MavenConfigCheck implements BuildCheck {
    @Override
    public CheckCode getCode() {
        return CheckCode.MAVEN_CONFIG;
    }

    @Override
    public boolean isRequired() {
        return true;
    }

    @Override
    public boolean isApplicable(ProjectContext context) {
        return context.isMavenProject();
    }

    @Override
    public CheckOutcome check(ProjectContext context) {
        DocumentBuilder parser = createParser();
        try (var input = new ByteArrayInputStream(context.pomContent())) {
            Element project = parser.parse(input).getDocumentElement();
            if (!"project".equals(project.getLocalName())) {
                return new CheckOutcome(CheckStatus.FAILED, "pom.xml must have a project root element");
            }
            if (!hasNonBlankChild(project, "modelVersion") || !hasNonBlankChild(project, "artifactId")) {
                return new CheckOutcome(CheckStatus.FAILED, "pom.xml must declare non-blank modelVersion and artifactId");
            }
            Element parent = findChild(project, "parent");
            if (!hasProjectOrParentValue(project, parent, "groupId")
                    || !hasProjectOrParentValue(project, parent, "version")) {
                return new CheckOutcome(CheckStatus.FAILED, "pom.xml must declare groupId and version in project or parent");
            }
            return new CheckOutcome(CheckStatus.PASSED, "pom.xml declares the required Maven elements");
        } catch (SAXException exception) {
            return new CheckOutcome(CheckStatus.FAILED, "pom.xml is malformed or contains prohibited XML");
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not read pom.xml", exception);
        }
    }

    private DocumentBuilder createParser() {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newDefaultInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            factory.setXIncludeAware(false);

            DocumentBuilder parser = factory.newDocumentBuilder();
            parser.setErrorHandler(new DefaultHandler());
            return parser;
        } catch (ParserConfigurationException exception) {
            throw new IllegalStateException("Could not configure the XML parser", exception);
        }
    }

    private boolean hasProjectOrParentValue(Element project, Element parent, String localName) {
        return hasNonBlankChild(project, localName) || (parent != null && hasNonBlankChild(parent, localName));
    }

    private boolean hasNonBlankChild(Element parent, String localName) {
        Element child = findChild(parent, localName);
        return child != null && !child.getTextContent().isBlank();
    }

    private Element findChild(Element parent, String localName) {
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element element && localName.equals(element.getLocalName())
                    && Objects.equals(parent.getNamespaceURI(), element.getNamespaceURI())) {
                return element;
            }
        }
        return null;
    }
}
