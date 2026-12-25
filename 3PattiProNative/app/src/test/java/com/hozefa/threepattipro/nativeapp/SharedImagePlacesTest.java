package com.hozefa.threepattipro.nativeapp;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class SharedImagePlacesTest {
    private static List<NativeImageShare.RankRow> rows(long... scores){List<NativeImageShare.RankRow> out=new ArrayList<>();for(long score:scores)out.add(new NativeImageShare.RankRow("P",score,1,0,0,0,0));return out;}
    @Test public void equalPointsShareAPlaceLikeOnTheRanksPage(){
        List<NativeImageShare.RankRow> rows=rows(500,300,300,300,-20,-90,-90);int[] expected={1,2,2,2,5,6,6};
        for(int i=0;i<expected.length;i++)assertEquals("row "+i,expected[i],NativeImageShare.place(rows,i));
        List<Map<String,Object>> board=new ArrayList<>();for(int i=0;i<rows.size();i++)board.add(FirebaseGateway.map("id","p"+i,"name","P"+i,"score",rows.get(i).score,"roundsPlayed",1));
        List<ScoreboardModel.Row> page=ScoreboardModel.standings(board).rows;for(int i=0;i<expected.length;i++)assertEquals("Ranks page row "+i,expected[i],page.get(i).rank);
    }
}
