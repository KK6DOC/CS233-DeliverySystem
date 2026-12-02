import java.io.IOException;
import java.nio.file.Path;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

/**
 * Where the program starts.
 *
 * <p>It reads the command-line options, opens the data folder, and then starts
 * either the desktop window (the default) or the terminal version ({@code --cli}).
 * Both versions share one DeliverySystem, so they follow exactly the same rules.
 */
public class Main {
    // Options:
    //   --cli              use the terminal version instead of the window
    //   --data-dir folder  keep the saved files somewhere else (handy for a clean demo)
    //   --help             print how to run it
    // If Menu.txt isn't in the current folder, we're probably running from the packaged JAR
    // somewhere else, so it uses the Menu.txt next to the JAR and saves data in a
    // ".cs233-delivery" folder in the user's home. If startup fails (a broken file, the
    // folder already open), it shows the reason instead of crashing silently.
    public static void main(String[] args) {
        boolean cli = false;
        Path directory = Path.of("data");
        try {
            Path startingMenu = Path.of("Menu.txt");
            if (!java.nio.file.Files.exists(startingMenu)) {
                Path jar = Path.of(Main.class.getProtectionDomain().getCodeSource().getLocation().toURI());
                startingMenu = jar.getParent().resolve("Menu.txt");
                directory = Path.of(System.getProperty("user.home"), ".cs233-delivery");
            }
            for (int i = 0; i < args.length; i++) {
                switch (args[i]) {
                    case "--cli" -> cli = true;
                    case "--data-dir" -> {
                        if (++i == args.length) {
                            throw new IllegalArgumentException("Give a folder after --data-dir.");
                        }
                        directory = Path.of(args[i]);
                    }
                    case "--help" -> {
                        System.out.println("Usage: java -cp build/classes Main [--cli] [--data-dir folder]");
                        return;
                    }
                    default -> throw new IllegalArgumentException("Unknown option: " + args[i]);
                }
            }
            if (!cli && java.awt.GraphicsEnvironment.isHeadless()) {
                throw new IllegalArgumentException("A desktop display is unavailable. Start with --cli for terminal mode.");
            }
            DeliverySystem system = new DeliverySystem(directory, startingMenu);
            if (cli) {
                try (system) {
                    new TerminalApp(system).run();
                }
            } else {
                SwingUtilities.invokeLater(() -> new DeliveryApp(system).setVisible(true));
            }
        } catch (IOException | IllegalArgumentException | java.net.URISyntaxException ex) {
            System.err.println("Could not start or save the app: " + ex.getMessage());
            if (!cli && !java.awt.GraphicsEnvironment.isHeadless()) {
                JOptionPane.showMessageDialog(null, ex.getMessage(), "Delivery System", JOptionPane.ERROR_MESSAGE);
            }
            System.exit(1);
        }
    }
}
