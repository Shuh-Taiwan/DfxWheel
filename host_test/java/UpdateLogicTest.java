import com.js.dfxplay.UpdateLogic;

public class UpdateLogicTest {
    private static int failures = 0;

    private static void check(String label, boolean ok) {
        if (!ok) {
            failures++;
            System.out.println("FAIL: " + label);
        }
    }

    public static void main(String[] args) {
        check("v prefix", UpdateLogic.isNewer("1.1.3", "v1.1.4"));
        check("same", !UpdateLogic.isNewer("1.1.4", "v1.1.4"));
        check("older", !UpdateLogic.isNewer("1.1.4", "v1.1.3"));
        check("minor", UpdateLogic.isNewer("1.1.9", "1.2.0"));
        check("major", UpdateLogic.isNewer("1.9.9", "v2.0.0"));
        check("missing parts equal", UpdateLogic.compare("1.2", "1.2.0") == 0);
        check("missing parts newer", UpdateLogic.isNewer("1.2", "1.2.1"));
        check("suffix ignored", UpdateLogic.compare("1.1.4", "v1.1.4+build5") == 0);
        check("empty latest", !UpdateLogic.isNewer("1.1.4", ""));
        check("null latest", !UpdateLogic.isNewer("1.1.4", null));
        check("normalize", "1.1.4".equals(UpdateLogic.normalize(" v1.1.4 ")));
        if (failures > 0) {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }
        System.out.println("UpdateLogicTest: all passed");
    }
}
