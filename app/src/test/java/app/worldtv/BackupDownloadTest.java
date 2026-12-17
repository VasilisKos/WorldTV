package app.worldtv;

import org.junit.Test;
import java.io.ByteArrayOutputStream;
import static org.junit.Assert.*;

public class BackupDownloadTest {
    @Test public void allowEightMiBButNeverDownloadAnOversizedBackup() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        BackupServer.writeBackup(out, new byte[8388608]);
        assertTrue(out.toString("ISO-8859-1").startsWith("HTTP/1.1 200 "));
        out.reset();
        BackupServer.writeBackup(out, new byte[8388609]);
        assertTrue(out.toString("ISO-8859-1").startsWith("HTTP/1.1 413 "));
        assertFalse(out.toString("ISO-8859-1").contains("attachment"));
    }
}
