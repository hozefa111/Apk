package com.hozefa.threepattipro.nativeapp;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/** Two choices per row. Hidden children leave no hole; very large text or a narrow screen uses one column. */
final class PairGrid extends ViewGroup {
    private final int gap,minimum;private final boolean single;
    PairGrid(Context context){
        super(context);float density=context.getResources().getDisplayMetrics().density;gap=Math.round(8*density);minimum=Math.round(48*density);
        single=context.getResources().getConfiguration().fontScale>1.35f||context.getResources().getConfiguration().screenWidthDp<320;
    }
    private int columns(){return single?1:2;}
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        int width=MeasureSpec.getSize(widthSpec),columns=columns(),cell=(width-gap*(columns-1))/columns,total=0,row=0,column=0;
        for(int i=0;i<getChildCount();i++){
            View child=getChildAt(i);if(child.getVisibility()==GONE)continue;
            child.measure(MeasureSpec.makeMeasureSpec(cell,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
            row=Math.max(row,Math.max(minimum,child.getMeasuredHeight()));
            if(++column==columns){total+=row+gap;row=0;column=0;}
        }
        if(column>0)total+=row+gap;
        setMeasuredDimension(width,Math.max(0,total-gap));
    }
    @Override protected void onLayout(boolean changed,int left,int top,int right,int bottom){
        int columns=columns(),cell=(right-left-gap*(columns-1))/columns,y=0;java.util.List<View> shown=new java.util.ArrayList<>();
        for(int i=0;i<getChildCount();i++)if(getChildAt(i).getVisibility()!=GONE)shown.add(getChildAt(i));
        boolean rtl=getLayoutDirection()==LAYOUT_DIRECTION_RTL;
        for(int start=0;start<shown.size();start+=columns){
            int height=minimum;for(int k=start;k<Math.min(shown.size(),start+columns);k++)height=Math.max(height,shown.get(k).getMeasuredHeight());
            for(int k=start;k<Math.min(shown.size(),start+columns);k++){
                View child=shown.get(k);int at=rtl?columns-1-(k-start):k-start,x=at*(cell+gap);
                child.measure(MeasureSpec.makeMeasureSpec(cell,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(height,MeasureSpec.EXACTLY));child.layout(x,y,x+cell,y+height);
            }
            y+=height+gap;
        }
    }
}
