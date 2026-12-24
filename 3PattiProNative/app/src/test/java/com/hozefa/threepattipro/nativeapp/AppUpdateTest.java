package com.hozefa.threepattipro.nativeapp;
import static org.junit.Assert.*;
import org.junit.Test;
public class AppUpdateTest {
    private String release(String tag,boolean draft,String url){return "{\"tag_name\":\""+tag+"\",\"draft\":"+draft+",\"prerelease\":false,\"assets\":[{\"browser_download_url\":\"https://github.com/hozefa111/Apk/releases/download/x/SHA256SUMS\"},{\"browser_download_url\":\""+url+"\"}]}";}
    private String apk(String v){return "https://github.com/hozefa111/Apk/releases/download/three-patti-pro-v"+v+"/a.apk";}
    @Test public void choosesNewestPattiReleaseByNumberAndIgnoresOrbitDraftsAndOtherHosts()throws Exception{
        String json="["+release("v9.9.9",false,apk("9.9.9"))+","+release("three-patti-pro-v2.8.9",false,apk("2.8.9"))+","+release("three-patti-pro-v2.8.10",false,apk("2.8.10"))+","
            +release("three-patti-pro-v3.0.0",true,apk("3.0.0"))+","+release("three-patti-pro-v4.0.0",false,"https://example.com/hozefa111/Apk/releases/download/a.apk")+"]";
        AppUpdate found=AppUpdate.newest(json,"2.8.0");assertEquals("2.8.10",found.version);assertEquals(apk("2.8.10"),found.url);
        assertNull(AppUpdate.newest(json,"2.8.10"));assertNull(AppUpdate.newest("[]","2.8.0"));
    }
}
