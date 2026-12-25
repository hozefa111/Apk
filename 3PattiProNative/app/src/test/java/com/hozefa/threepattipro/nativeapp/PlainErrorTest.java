package com.hozefa.threepattipro.nativeapp;

import java.io.IOException;
import java.net.*;
import java.util.concurrent.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class PlainErrorTest {
    private static final String OWN="Someone changed this in the meantime. Refresh and try again. The newer version was kept.";
    /** The wrapper used inside a transaction: same sentence, other class. */
    private static final class Conflict extends IllegalStateException {Conflict(Exception cause){super(cause.getMessage(),cause);}}
    @Test public void ownSentencesSurviveEveryWrapperWithoutClassNames(){
        Exception waited=new ExecutionException(new Conflict(new IOException(OWN)));
        assertTrue("This is what players used to see",waited.getMessage().contains("Conflict: "));
        assertEquals(OWN,PlainError.text(waited));assertEquals(OWN,PlainError.text(new IOException(OWN)));
        assertEquals(OWN,PlainError.text(new RuntimeException(new ExecutionException(new IOException(OWN)))));
    }
    @Test public void connectionProblemsAreExplainedWithoutHostNamesOrCodes(){
        for(Exception e:new Exception[]{new UnknownHostException("Unable to resolve host \"a.b.workers.dev\": No address associated with hostname"),new ConnectException("Failed to connect to /1.2.3.4:443"),new SocketException("Software caused connection abort"),new javax.net.ssl.SSLException("Read error: ssl=0x7a: I/O error during system call"),new java.io.EOFException("\\n not found: limit=0")}){
            assertEquals(PlainError.CONNECTION,PlainError.text(e));assertEquals(PlainError.CONNECTION,PlainError.text(new ExecutionException(e)));
        }
        assertEquals(PlainError.SLOW,PlainError.text(new TimeoutException("Timed out waiting for Task")));assertEquals(PlainError.SLOW,PlainError.text(new SocketTimeoutException("timeout")));
        for(String code:new String[]{"UNAVAILABLE","ABORTED","UNKNOWN","INTERNAL","CANCELLED"})assertEquals(PlainError.CONNECTION,PlainError.code(code));
        assertEquals(PlainError.ACCOUNT,PlainError.code("PERMISSION_DENIED"));assertEquals(PlainError.LIMIT,PlainError.code("RESOURCE_EXHAUSTED"));assertEquals(PlainError.SLOW,PlainError.code("DEADLINE_EXCEEDED"));assertEquals(PlainError.UNKNOWN,PlainError.code("INVALID_ARGUMENT"));
    }
    @Test public void aMoreExactSentenceWinsOverItsNetworkCause(){
        String exact="Checking your login took too long. Check your connection and try again.";
        assertEquals(exact,PlainError.text(new IOException(exact,new TimeoutException("Timed out waiting for Task"))));
    }
    @Test public void fullStorageIsNamed(){
        assertEquals(PlainError.STORAGE,PlainError.text(new IOException("write failed: ENOSPC (No space left on device)")));
        assertEquals(PlainError.STORAGE,PlainError.text(new IllegalStateException("Cache row rejected",new RuntimeException("database or disk is full (code 13 SQLITE_FULL)"))));
    }
    @Test public void technicalOrMissingTextUsesTheFallback(){
        for(Exception e:new Exception[]{new NullPointerException(),new IllegalStateException("java.lang.String cannot be cast to java.util.Map"),new IOException("INVALID_LOGIN_CREDENTIALS"),new RuntimeException("x$1: broken thing"),new org.json.JSONException("No value for documents")}){
            assertEquals(PlainError.UNKNOWN,PlainError.text(e));assertEquals("This file is not a valid backup.",PlainError.text(e,"This file is not a valid backup."));
        }
        assertEquals(PlainError.UNKNOWN,PlainError.text(null));
    }
    @Test public void aFailureThatIsItsOwnCauseEnds(){
        Exception loop=new Exception("a loop"){@Override public synchronized Throwable getCause(){return this;}};
        assertEquals("a loop",PlainError.text(loop));
    }
}
