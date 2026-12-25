package com.hozefa.threepattipro.nativeapp;
import java.util.*;

/**
 * Separates rounds played against a computer from every other round. Presentation only:
 * saved rounds are never changed, so main and computer totals always add up to the old combined total.
 */
final class ScoreKind {
    private ScoreKind(){}
    static final String MAIN="Main",COMPUTER="vs Computer";
    static String name(boolean computer){return computer?COMPUTER:MAIN;}
    private static boolean botId(Object id){return id!=null&&String.valueOf(id).startsWith("bot_");}
    /** An online round in which at least one computer held a seat. Decided per round, not per session. */
    static boolean computer(Map<String,Object> round){
        if(round==null||!"online".equals(round.get("source")))return false;
        Object seats=round.get("participants");
        if(seats instanceof List)for(Object seat:(List<?>)seats)if(seat instanceof Map&&("bot".equals(((Map<?,?>)seat).get("kind"))||botId(((Map<?,?>)seat).get("playerId"))))return true;
        // Fallback when a saved round has no seat details: computers always use generated bot_ ids.
        Object ids=round.get("participantIds"),scores=round.get("scoreChanges");
        if(ids instanceof List)for(Object id:(List<?>)ids)if(botId(id))return true;
        if(scores instanceof Map)for(Object id:((Map<?,?>)scores).keySet())if(botId(id))return true;
        return false;
    }
    /** Keeps the input order. */
    static List<Map<String,Object>> select(List<Map<String,Object>> rounds,boolean computer){
        List<Map<String,Object>> out=new ArrayList<>();
        for(Map<String,Object> round:rounds)if(computer(round)==computer)out.add(round);
        return out;
    }
}
