package co.unicauca.saberpro.frontend.ui;

import co.unicauca.saberpro.frontend.AppContext;
import co.unicauca.saberpro.frontend.client.ApiException;
import co.unicauca.saberpro.frontend.facade.BancoPreguntasFacade;
import co.unicauca.saberpro.frontend.model.Models.QuestionVersionView;
import co.unicauca.saberpro.frontend.model.Models.QuestionView;
import co.unicauca.saberpro.frontend.model.Models.ReviewHistoryView;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.List;
import java.util.concurrent.ExecutionException;

/**
 * HU06: historial de revisiones de una pregunta. Muestra cada ronda (version
 * revisada, revisores, veredicto y observaciones) y las versiones de la
 * pregunta. Los datos se cargan en segundo plano para no congelar la ventana.
 *
 * Si la pregunta esta Rechazada, el autor puede abrir desde aqui el
 * formulario de la version mejorada con las observaciones a la vista.
 */
public class ReviewHistoryDialog extends JDialog {

    private final AppContext context;
    private final QuestionView question;
    private final JTextArea area = new JTextArea(26, 70);
    private final JButton btnRevise = UiTheme.primaryButton("Crear version mejorada");
    private ReviewHistoryView history;

    public ReviewHistoryDialog(Window owner, AppContext context, QuestionView question) {
        super(owner, "Historial de revisiones", ModalityType.MODELESS);
        this.context = context;
        this.question = question;
        buildUi();
        load();
    }

    private void buildUi() {
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        JPanel root = new JPanel(new BorderLayout());
        UiTheme.applyBackground(root);
        root.add(UiTheme.header("Historial de revisiones"), BorderLayout.NORTH);

        JLabel title = new JLabel(question.directQuestion() + "  (version " + question.version() + ")");
        title.setForeground(UiTheme.TEXT);
        title.setFont(title.getFont().deriveFont(Font.BOLD));
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setText("Cargando...");

        JPanel center = new JPanel(new BorderLayout(0, 8));
        center.setBorder(new EmptyBorder(12, 16, 4, 16));
        UiTheme.applyBackground(center);
        center.add(title, BorderLayout.NORTH);
        center.add(new JScrollPane(area), BorderLayout.CENTER);
        root.add(center, BorderLayout.CENTER);

        JPanel bar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 10));
        UiTheme.applyBackground(bar);
        bar.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, UiTheme.PRIMARY));
        JButton btnClose = UiTheme.secondaryButton("Cerrar");
        btnClose.addActionListener(e -> dispose());
        bar.add(btnClose);
        btnRevise.setVisible(question.revisable());
        btnRevise.setEnabled(false);
        btnRevise.addActionListener(e -> openRevision());
        bar.add(btnRevise);
        root.add(bar, BorderLayout.SOUTH);

        setContentPane(root);
        pack();
        setLocationRelativeTo(getOwner());
    }

    private void load() {
        new SwingWorker<Data, Void>() {
            @Override
            protected Data doInBackground() {
                BancoPreguntasFacade facade = context.getFacade();
                return new Data(facade.reviewHistory(question.id()), facade.listQuestionVersions(question.id()));
            }

            @Override
            protected void done() {
                try {
                    Data data = get();
                    history = data.history();
                    area.setText(ReviewHistoryFormatter.format(data.history(), data.versions()));
                    area.setCaretPosition(0);
                    btnRevise.setEnabled(true);
                } catch (ExecutionException ex) {
                    area.setText("No fue posible cargar el historial de revisiones.");
                    if (ex.getCause() instanceof ApiException api) {
                        Dialogs.showApiError(ReviewHistoryDialog.this, api, "Historial de revisiones");
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            }
        }.execute();
    }

    /** Abre el formulario de version mejorada con las observaciones de la ultima evaluacion. */
    private void openRevision() {
        String observations = history != null ? history.latestObservations() : null;
        CreateQuestionFrame.forRevision(context, question, observations).setVisible(true);
        dispose();
    }

    private record Data(ReviewHistoryView history, List<QuestionVersionView> versions) {
    }
}
