package com.hozefa.threepattipro.nativeapp;

import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.firestore.FirebaseFirestoreException;
import java.io.EOFException;
import java.io.InterruptedIOException;
import java.net.*;
import java.util.concurrent.*;
import java.util.regex.Pattern;

/** One sentence a player understands for any failure. Class names and server codes never reach the screen. */
final class PlainError {
    static final String CONNECTION="The connection was interrupted. Check your internet and try again.";
    static final String SLOW="The connection is too slow. Check the list first, then try again.";
    static final String LIMIT="The daily limit is used up. Try again later.";
    static final String ACCOUNT="This account is not allowed to do that. Log in with the admin account and try again.";
    static final String STORAGE="This phone has no free storage. Free some space and try again.";
    static final String UNKNOWN="Something went wrong. Please try again.";
    /** Package names, exception names, SERVER_CODES and database codes: written for programmers, not players. */
    private static final Pattern TECHNICAL=Pattern.compile("Exception|\\w+\\.\\w+\\.\\w+|\\b[A-Z]+_[A-Z_]+\\b|\\(code \\d+|errno|\\$");
    private PlainError(){}
    static String text(Throwable failure){return text(failure,UNKNOWN);}
    /** The fallback is used when the failure has no sentence of its own, for example for a broken file. */
    static String text(Throwable failure,String fallback){
        Throwable t=failure;
        // Waiting for a result wraps the real failure; the wrapper only adds a class name.
        for(int depth=0;depth<12&&t!=null&&t.getCause()!=null&&t.getCause()!=t&&wrapper(t);depth++)t=t.getCause();
        if(t==null)return fallback;
        Throwable cause=t;for(int depth=0;depth<12&&cause!=null;depth++,cause=cause.getCause())if(storage(cause))return STORAGE;
        if(t instanceof FirebaseFirestoreException)return code(((FirebaseFirestoreException)t).getCode().name());
        if(t instanceof TimeoutException||t instanceof InterruptedIOException)return SLOW;
        if(t instanceof FirebaseNetworkException||t instanceof SocketException||t instanceof UnknownHostException||t instanceof EOFException
                ||t instanceof ProtocolException||t instanceof javax.net.ssl.SSLException)return CONNECTION;
        String own=t.getMessage();
        boolean sentence=own!=null&&own.trim().indexOf(' ')>0&&!TECHNICAL.matcher(own).find()&&!(t instanceof org.json.JSONException);
        return sentence?own:fallback;
    }
    static String code(String name){
        switch(name){
            case "PERMISSION_DENIED":case "UNAUTHENTICATED":return ACCOUNT;
            case "RESOURCE_EXHAUSTED":return LIMIT;
            case "DEADLINE_EXCEEDED":return SLOW;
            case "UNAVAILABLE":case "ABORTED":case "CANCELLED":case "INTERNAL":case "UNKNOWN":return CONNECTION;
            default:return UNKNOWN;
        }
    }
    private static boolean wrapper(Throwable t){
        String message=t.getMessage(),inner=t.getCause().getMessage();
        return t instanceof ExecutionException||message==null||message.equals(t.getCause().toString())||message.equals(inner);
    }
    private static boolean storage(Throwable t){
        String message=t.getMessage();return message!=null&&(message.contains("ENOSPC")||message.contains("No space left")||message.contains("SQLITE_FULL"));
    }
}
