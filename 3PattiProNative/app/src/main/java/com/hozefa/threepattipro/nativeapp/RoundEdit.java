package com.hozefa.threepattipro.nativeapp;

import java.util.*;
import java.util.function.Function;

/** Correction of one saved manual round. Players and time stay; points always come from ScoreRules. */
final class RoundEdit {
    final List<String> players;final Set<String> partners=new LinkedHashSet<>();
    String hukum,result;int bid;
    private final Map<String,Object> original;
    RoundEdit(Map<String,Object> round){
        original=round;players=new ArrayList<>(AdvancedAnalytics.ids(round.get("playerIds")));
        partners.addAll(AdvancedAnalytics.ids(round.get("partnerIds")));
        hukum=AdvancedAnalytics.text(round,"hukumId");result=AdvancedAnalytics.text(round,"result");bid=(int)AdvancedAnalytics.number(round.get("bid"));
    }
    static boolean allowed(Map<String,Object> round){
        return "hukum".equals(AdvancedAnalytics.text(round,"type"))&&!"online".equals(AdvancedAnalytics.text(round,"source"))
            &&AdvancedAnalytics.ids(round.get("playerIds")).size()>=3&&!AdvancedAnalytics.text(round,"_updateTime").isEmpty();
    }
    void chooseHukum(String id){hukum=id;partners.remove(id);}
    void togglePartner(String id){if(!id.equals(hukum)&&!partners.add(id))partners.remove(id);}
    void changeBid(int step){bid=Math.max(155,Math.min(250,bid+step));}
    /** Null while the selections do not form a valid round. */
    Map<String,Integer> scores(){try{return ScoreRules.calculate(players,bid,hukum,new ArrayList<>(partners),result);}catch(IllegalArgumentException incomplete){return null;}}
    boolean changed(){
        return bid!=AdvancedAnalytics.number(original.get("bid"))||!hukum.equals(AdvancedAnalytics.text(original,"hukumId"))
            ||!result.equals(AdvancedAnalytics.text(original,"result"))||!partners.equals(AdvancedAnalytics.ids(original.get("partnerIds")));
    }
    long before(String id){return AdvancedAnalytics.delta(original,id);}
    Map<String,Object> fields(Function<String,String> name){
        Map<String,Integer> scores=scores();if(scores==null)throw new IllegalStateException("Incomplete round");
        List<String> partnerIds=new ArrayList<>(),partnerNames=new ArrayList<>(),otherIds=new ArrayList<>(),otherNames=new ArrayList<>();
        for(String id:players)if(partners.contains(id)){partnerIds.add(id);partnerNames.add(name.apply(id));}
            else if(!id.equals(hukum)){otherIds.add(id);otherNames.add(name.apply(id));}
        Map<String,Object> out=new LinkedHashMap<>();
        out.put("bid",bid);out.put("hukumId",hukum);out.put("hukumName",name.apply(hukum));out.put("partnerIds",partnerIds);out.put("partnerNames",partnerNames);
        out.put("nonPartnerIds",otherIds);out.put("nonPartnerNames",otherNames);out.put("result",result);out.put("scoreChanges",new LinkedHashMap<String,Object>(scores));
        return out;
    }
}
