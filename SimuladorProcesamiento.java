import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.List;
import java.util.concurrent.*;

public class SimuladorProcesamiento {

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            SimuladorProcesamientoModel model = new SimuladorProcesamientoModel();
            SimuladorProcesamientoView view = new SimuladorProcesamientoView();
            new SimuladorProcesamientoController(model, view).initialize();
        });
    }
}

class SimuladorProcesamientoModel {
    private static final int TASK_DURATION_MS = 500;

    public SimulationResult runSequential(int tasks, ProgressCallback callback) throws InterruptedException {
        long startTime = System.currentTimeMillis();
        for (int i = 0; i < tasks; i++) {
            String message = simulateTask(i);
            if (callback != null) {
                callback.update(i + 1, tasks, message);
            }
        }
        long elapsed = System.currentTimeMillis() - startTime;
        return new SimulationResult("Secuencial", tasks, elapsed);
    }

    public SimulationResult runParallel(int tasks, int threads, ProgressCallback callback) throws InterruptedException, ExecutionException {
        long startTime = System.currentTimeMillis();
        ExecutorService pool = Executors.newFixedThreadPool(Math.max(1, Math.min(threads, tasks)));
        CompletionService<String> completion = new ExecutorCompletionService<>(pool);

        for (int i = 0; i < tasks; i++) {
            final int taskId = i;
            completion.submit(() -> simulateTask(taskId));
        }

        for (int completed = 1; completed <= tasks; completed++) {
            Future<String> future = completion.take();
            String message = future.get();
            if (callback != null) {
                callback.update(completed, tasks, message);
            }
        }

        pool.shutdown();
        pool.awaitTermination(1, TimeUnit.MINUTES);
        long elapsed = System.currentTimeMillis() - startTime;
        return new SimulationResult("Paralelo", tasks, elapsed);
    }

    private String simulateTask(int id) throws InterruptedException {
        Thread.sleep(TASK_DURATION_MS);
        return "Tarea " + id + " completada en " + Thread.currentThread().getName();
    }

    interface ProgressCallback {
        void update(int completed, int total, String message);
    }

    static class SimulationResult {
        private final String mode;
        private final int tasks;
        private final long elapsedMillis;

        public SimulationResult(String mode, int tasks, long elapsedMillis) {
            this.mode = mode;
            this.tasks = tasks;
            this.elapsedMillis = elapsedMillis;
        }

        public String getMode() {
            return mode;
        }

        public int getTasks() {
            return tasks;
        }

        public long getElapsedMillis() {
            return elapsedMillis;
        }
    }
}

class SimuladorProcesamientoView extends JFrame {
    private final JTextField tasksField = new JTextField("10", 5);
    private final JComboBox<String> modeCombo = new JComboBox<>(new String[]{"Secuencial", "Paralelo"});
    private final JSpinner threadsSpinner = new JSpinner(new SpinnerNumberModel(4, 1, 16, 1));
    private final JButton startButton = new JButton("Iniciar simulación");
    private final JTextArea logArea = new JTextArea(12, 40);
    private final JProgressBar progressBar = new JProgressBar(0, 100);
    private final JLabel statusLabel = new JLabel("Listo para simular.");

    public SimuladorProcesamientoView() {
        super("Simulador de Procesamiento MVC");
        buildInterface();
    }

    private void buildInterface() {
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout(10, 10));

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 10));
        controls.add(new JLabel("Tareas:"));
        controls.add(tasksField);
        controls.add(new JLabel("Modo:"));
        controls.add(modeCombo);
        controls.add(new JLabel("Hilos:"));
        controls.add(threadsSpinner);
        controls.add(startButton);

        logArea.setEditable(false);
        logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        JScrollPane scrollPane = new JScrollPane(logArea);

        JPanel bottomPanel = new JPanel(new BorderLayout(6, 6));
        bottomPanel.add(progressBar, BorderLayout.NORTH);
        bottomPanel.add(statusLabel, BorderLayout.SOUTH);

        add(controls, BorderLayout.NORTH);
        add(scrollPane, BorderLayout.CENTER);
        add(bottomPanel, BorderLayout.SOUTH);

        pack();
        setLocationRelativeTo(null);
        setVisible(true);
    }

    public int getTasks() {
        try {
            return Math.max(1, Integer.parseInt(tasksField.getText().trim()));
        } catch (NumberFormatException ex) {
            return 10;
        }
    }

    public String getMode() {
        return (String) modeCombo.getSelectedItem();
    }

    public int getThreadCount() {
        return (Integer) threadsSpinner.getValue();
    }

    public void addStartAction(ActionListener listener) {
        startButton.addActionListener(listener);
    }

    public void setProgress(int value) {
        progressBar.setValue(value);
    }

    public void appendLog(String message) {
        logArea.append(message + "\n");
        logArea.setCaretPosition(logArea.getDocument().getLength());
    }

    public void setStatus(String status) {
        statusLabel.setText(status);
    }

    public void setControlsEnabled(boolean enabled) {
        tasksField.setEnabled(enabled);
        modeCombo.setEnabled(enabled);
        threadsSpinner.setEnabled(enabled && "Paralelo".equals(getMode()));
        startButton.setEnabled(enabled);
    }

    public void addModeChangeListener(ActionListener listener) {
        modeCombo.addActionListener(listener);
    }
}

class SimuladorProcesamientoController {
    private final SimuladorProcesamientoModel model;
    private final SimuladorProcesamientoView view;

    public SimuladorProcesamientoController(SimuladorProcesamientoModel model, SimuladorProcesamientoView view) {
        this.model = model;
        this.view = view;
    }

    public void initialize() {
        view.addStartAction(this::handleStart);
        view.addModeChangeListener(e -> view.setControlsEnabled(true));
        view.setControlsEnabled(true);
    }

    private void handleStart(ActionEvent event) {
        int tasks = view.getTasks();
        String mode = view.getMode();
        int threads = view.getThreadCount();

        view.setProgress(0);
        view.setStatus("Ejecutando " + mode.toLowerCase() + "...");
        view.appendLog("--- Iniciando simulación en modo " + mode + " ---");
        view.setControlsEnabled(false);

        SwingWorker<SimuladorProcesamientoModel.SimulationResult, String> worker = new SwingWorker<>() {
            @Override
            protected SimuladorProcesamientoModel.SimulationResult doInBackground() throws Exception {
                if (mode.equals("Secuencial")) {
                    return model.runSequential(tasks, (completed, total, message) -> {
                        int percent = (int) ((completed / (double) total) * 100);
                        publish(message, String.valueOf(percent));
                    });
                } else {
                    return model.runParallel(tasks, threads, (completed, total, message) -> {
                        int percent = (int) ((completed / (double) total) * 100);
                        publish(message, String.valueOf(percent));
                    });
                }
            }

            @Override
            protected void process(List<String> chunks) {
                for (String chunk : chunks) {
                    if (chunk.matches("\\d+")) {
                        view.setProgress(Integer.parseInt(chunk));
                    } else {
                        view.appendLog(chunk);
                    }
                }
            }

            @Override
            protected void done() {
                try {
                    SimuladorProcesamientoModel.SimulationResult result = get();
                    view.appendLog("--- Terminado: " + result.getMode() + " en " + result.getElapsedMillis() + " ms ---");
                    view.setStatus("Listo. Tiempo: " + result.getElapsedMillis() + " ms.");
                } catch (InterruptedException | ExecutionException e) {
                    view.appendLog("Error: " + e.getCause().getMessage());
                    view.setStatus("Error durante la simulación.");
                } finally {
                    view.setControlsEnabled(true);
                }
            }
        };

        worker.execute();
    }
}
