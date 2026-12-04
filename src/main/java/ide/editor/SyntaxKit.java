package ide.editor;

import javax.swing.text.DefaultEditorKit;
import javax.swing.text.Document;
import javax.swing.text.Element;
import javax.swing.text.PlainDocument;
import javax.swing.text.PlainView;
import javax.swing.text.View;
import javax.swing.text.ViewFactory;

/** Editor kit whose views colour text with the language's lexer, or plain views when there is none. */
final class SyntaxKit extends DefaultEditorKit implements ViewFactory {
  private static final String STATES = "ide.lineStates";
  private final Lexer lexer;

  SyntaxKit(Lexer lexer) {
    this.lexer = lexer;
  }

  @Override
  public String getContentType() {
    return "text/plain";
  }

  @Override
  public ViewFactory getViewFactory() {
    return this;
  }

  @Override
  public Document createDefaultDocument() {
    return new PlainDocument();
  }

  @Override
  public View create(Element elem) {
    if (lexer == null) return new PlainView(elem);
    Document doc = elem.getDocument();
    LineStates states = (LineStates) doc.getProperty(STATES);
    if (states == null) {
      states = new LineStates(doc, lexer);
      doc.putProperty(STATES, states);
    }
    return new SyntaxView(elem, states);
  }

  static LineStates statesOf(Document doc) {
    return (LineStates) doc.getProperty(STATES);
  }
}
