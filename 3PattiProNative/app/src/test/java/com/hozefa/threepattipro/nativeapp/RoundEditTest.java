package com.hozefa.threepattipro.nativeapp;
import static org.junit.Assert.*;
import java.util.*;
import org.junit.Test;
public class RoundEditTest {
    private Map<String,Object> round(){Map<String,Object> r=new HashMap<>();r.put("type","hukum");r.put("source","manual");r.put("_updateTime","sdk1:x");r.put("bid",155L);r.put("hukumId","a");r.put("partnerIds",Arrays.asList("b"));r.put("playerIds",Arrays.asList("a","b","c","d"));r.put("result","win");r.put("scoreChanges",new HashMap<>(ScoreRules.calculate(Arrays.asList("a","b","c","d"),155,"a",Arrays.asList("b"),"win")));return r;}
    @Test public void correctedRoundUsesTheSameScoringAsANewRound(){
        RoundEdit edit=new RoundEdit(round());assertFalse(edit.changed());
        edit.chooseHukum("b");assertNull("Old partner became Hukum, so a partner is missing",edit.scores());
        edit.togglePartner("c");edit.togglePartner("b");edit.changeBid(5);edit.result="loss";assertTrue(edit.changed());
        Map<String,Object> fields=edit.fields(id->"N"+id);
        assertEquals(ScoreRules.calculate(Arrays.asList("a","b","c","d"),160,"b",Arrays.asList("c"),"loss"),fields.get("scoreChanges"));
        assertEquals("Nb",fields.get("hukumName"));assertEquals(Arrays.asList("Nc"),fields.get("partnerNames"));assertEquals(Arrays.asList("a","d"),fields.get("nonPartnerIds"));
        assertFalse(fields.containsKey("timestamp"));assertFalse(fields.containsKey("playerIds"));assertEquals(310,edit.before("a"));
    }
    @Test public void bidStaysInRangeAndOnlySavedManualRoundsAreEditable(){
        RoundEdit edit=new RoundEdit(round());edit.changeBid(-5);assertEquals(155,edit.bid);for(int i=0;i<40;i++)edit.changeBid(5);assertEquals(250,edit.bid);
        assertTrue(RoundEdit.allowed(round()));Map<String,Object> online=round();online.put("source","online");assertFalse(RoundEdit.allowed(online));
        Map<String,Object> settlement=round();settlement.put("type","settlement");assertFalse(RoundEdit.allowed(settlement));
    }
}
