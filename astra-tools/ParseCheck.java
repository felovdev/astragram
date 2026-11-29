import javax.tools.*;
import com.sun.source.util.JavacTask;
import com.sun.source.tree.CompilationUnitTree;
import java.io.*;
import java.nio.file.*;
import java.util.*;

public class ParseCheck {
  public static void main(String[] args) throws Exception {
    JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
    StandardJavaFileManager fm = compiler.getStandardFileManager(diagnostics, null, null);
    List<File> files = new ArrayList<>();
    for (String arg : args) {
      Files.walk(Paths.get(arg)).filter(p -> p.toString().endsWith(".java")).forEach(p -> files.add(p.toFile()));
    }
    Iterable<? extends JavaFileObject> units = fm.getJavaFileObjectsFromFiles(files);
    JavacTask task = (JavacTask) compiler.getTask(null, fm, diagnostics, Arrays.asList("-proc:none"), null, units);
    int parsed = 0;
    for (CompilationUnitTree tree : task.parse()) { parsed++; }
    int errors = 0;
    for (Diagnostic<? extends JavaFileObject> d : diagnostics.getDiagnostics()) {
      if (d.getKind() == Diagnostic.Kind.ERROR) { errors++; System.out.println(d); }
    }
    System.out.println("parsed=" + parsed + " syntaxErrors=" + errors);
    System.exit(errors == 0 ? 0 : 1);
  }
}
