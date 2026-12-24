package com.hozefa.threepattipro.nativeapp;

import java.util.regex.*;
import org.json.*;

/** Finds the newest published 3 Patti PRO release. The repository also hosts Orbit Player releases. */
final class AppUpdate {
    static final String RELEASES="https://api.github.com/repos/hozefa111/Apk/releases?per_page=30";
    private static final String DOWNLOADS="https://github.com/hozefa111/Apk/releases/download/";
    private static final Pattern TAG=Pattern.compile("three-patti-pro-v(\\d{1,4})\\.(\\d{1,4})\\.(\\d{1,4})");
    final String version,url;
    AppUpdate(String version,String url){this.version=version;this.url=url;}
    /** Null when nothing newer than the installed version has a downloadable APK. */
    static AppUpdate newest(String json,String installed)throws JSONException{
        AppUpdate best=null;JSONArray releases=new JSONArray(json);
        for(int i=0;i<releases.length();i++){
            JSONObject release=releases.getJSONObject(i);Matcher tag=TAG.matcher(release.optString("tag_name"));
            if(!tag.matches()||release.optBoolean("draft")||release.optBoolean("prerelease"))continue;
            String version=tag.group(1)+"."+tag.group(2)+"."+tag.group(3);
            if(!newer(version,best==null?installed:best.version))continue;
            JSONArray assets=release.optJSONArray("assets");if(assets==null)continue;
            for(int n=0;n<assets.length();n++){
                String url=assets.getJSONObject(n).optString("browser_download_url");
                if(trusted(url)){best=new AppUpdate(version,url);break;}
            }
        }
        return best;
    }
    static boolean trusted(String url){return url!=null&&url.startsWith(DOWNLOADS)&&url.endsWith(".apk")&&!url.contains("..");}
    static boolean newer(String candidate,String installed){
        int[] a=parts(candidate),b=parts(installed);
        for(int i=0;i<3;i++)if(a[i]!=b[i])return a[i]>b[i];
        return false;
    }
    private static int[] parts(String version){
        Matcher m=Pattern.compile("(\\d{1,4})\\.(\\d{1,4})\\.(\\d{1,4}).*").matcher(version==null?"":version);
        return m.matches()?new int[]{Integer.parseInt(m.group(1)),Integer.parseInt(m.group(2)),Integer.parseInt(m.group(3))}:new int[3];
    }
}
