package android.database;

/**
 * Stands in for Android's class, which off-device keeps no message. Room reads the message to tell a row that is
 * already there from a failed write, so without it nothing can be saved twice in a test.
 */
public class SQLException extends RuntimeException {
    public SQLException() {
    }

    public SQLException(String error) {
        super(error);
    }

    public SQLException(String error, Throwable cause) {
        super(error, cause);
    }
}
