package dev.tiklog.client;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.graphics.Color;
import android.net.Uri;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.WindowManager;
import android.webkit.*;
import android.widget.*;
import org.json.*;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;

public final class MainActivity extends Activity {
    private static final String URL="https://www.tiktok.com/messages";
    private final Handler handler=new Handler(Looper.getMainLooper());
    private WebView web;
    private TextView status;
    private Button toggle;
    private LinearLayout archivePage, entries;
    private EditText search;
    private Archive archive;
    private String script="", account="";
    private boolean enabled=false, foreground=false, busy=false, logs=false;
    private int generation=0, captured=0;
    private final Runnable tick=new Runnable(){public void run(){poll(); if(foreground)handler.postDelayed(this,1500);}};
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String s,int size){TextView t=new TextView(this); t.setText(s);t.setTextSize(size);t.setTextColor(Color.WHITE);return t;}
    private Button button(String s,Runnable action){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setOnClickListener(v->action.run());return b;}
    private LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private boolean allowed(Uri u){String h=u.getHost();return "https".equals(u.getScheme())&&h!=null&&(h.equals("tiktok.com")||h.endsWith(".tiktok.com"))&&(u.getPort()==-1||u.getPort()==443)&&u.getUserInfo()==null;}
    private boolean messages(String url){if(url==null)return false;Uri u=Uri.parse(url);return allowed(u)&&"www.tiktok.com".equals(u.getHost())&&("/messages".equals(u.getPath())||"/messages/".equals(u.getPath()));}
    @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        LinearLayout root=vertical();root.setBackgroundColor(0xff111218);setContentView(root);
        TextView title=text("TikLog  /  alpha",23);title.setPadding(dp(16),dp(12),dp(16),dp(4));title.setTextColor(0xff25f4ee);root.addView(title);
        status=text("Capture off · Sign in on TikTok",13);status.setPadding(dp(16),dp(4),dp(16),dp(8));root.addView(status);
        LinearLayout nav=new LinearLayout(this);root.addView(nav);
        nav.addView(button("Chats",()->showLogs(false)),new LinearLayout.LayoutParams(0,-2,1));
        nav.addView(button("Archive",()->showLogs(true)),new LinearLayout.LayoutParams(0,-2,1));
        nav.addView(button("Settings",this::settings),new LinearLayout.LayoutParams(0,-2,1));
        toggle=button("Start capture",this::toggleCapture);root.addView(toggle);
        FrameLayout frame=new FrameLayout(this);root.addView(frame,new LinearLayout.LayoutParams(-1,0,1));
        web=new WebView(this);frame.addView(web,new FrameLayout.LayoutParams(-1,-1));
        WebView.setWebContentsDebuggingEnabled(false);WebSettings w=web.getSettings();w.setJavaScriptEnabled(true);w.setDomStorageEnabled(true);w.setAllowFileAccess(false);w.setAllowContentAccess(false);w.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);w.setSupportMultipleWindows(false);w.setJavaScriptCanOpenWindowsAutomatically(false);w.setMediaPlaybackRequiresUserGesture(true);w.setSafeBrowsingEnabled(true);
        CookieManager.getInstance().setAcceptCookie(true);CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
        web.setWebChromeClient(new WebChromeClient(){@Override public void onPermissionRequest(PermissionRequest request){request.deny();}});
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){if(!r.isForMainFrame())return false;if(allowed(r.getUrl()))return false;status.setText("External navigation blocked");return true;}
            @Override public void onPageStarted(WebView v,String url,android.graphics.Bitmap icon){generation++;if(!allowed(Uri.parse(url))){v.stopLoading();stop("Untrusted navigation blocked");return;}if(enabled)stop("Page changed · restart capture when ready");}
            @Override public void onReceivedSslError(WebView v,SslErrorHandler h,android.net.http.SslError e){h.cancel();stop("TLS error · connection blocked");}
        });
        archivePage=vertical();archivePage.setPadding(dp(12),dp(4),dp(12),dp(8));frame.addView(archivePage,new FrameLayout.LayoutParams(-1,-1));archivePage.setVisibility(View.GONE);
        search=new EditText(this);search.setSingleLine(true);search.setHint("Search local archive");archivePage.addView(search);search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){render();}public void afterTextChanged(Editable e){}});
        ScrollView sc=new ScrollView(this);entries=vertical();sc.addView(entries);archivePage.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
        try(java.io.InputStream in=getAssets().open("capture.js")){java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();byte[] buffer=new byte[4096];int n;while((n=in.read(buffer))!=-1)bytes.write(buffer,0,n);script=new String(bytes.toByteArray(),StandardCharsets.UTF_8);archive=new Archive(this);}catch(Exception e){status.setText("Archive unavailable · capture disabled");toggle.setEnabled(false);}
        web.loadUrl(URL);
    }
    private void toggleCapture(){if(enabled){stop("Capture off");return;}if(archive==null)return;if(logs||!messages(web.getUrl())){status.setText("Open a TikTok conversation first");return;}
        EditText label=new EditText(this);label.setSingleLine(true);label.setHint("Your account label (e.g. @username)");
        new AlertDialog.Builder(this).setTitle("Enable local archive?").setMessage("Use only your own account. Visible supported DMs will be retained locally, including previously seen text after a detectable recall. Respect others’ privacy and applicable rules. Capture stops outside the chat screen or app. Enter your account label to separate archives.").setView(label).setNegativeButton("Cancel",null).setPositiveButton("Enable",(d,w)->{String s=label.getText().toString().trim();if(s.isEmpty()||s.length()>100){status.setText("Enter a valid account label");return;}if(!foreground||logs||!messages(web.getUrl())){status.setText("Open a TikTok conversation first");return;}account=s;generation++;enabled=true;captured=0;toggle.setText("Stop capture");status.setText("Capture enabled · checking page support");}).show();
    }
    private void stop(String reason){enabled=false;generation++;account="";if(toggle!=null)toggle.setText("Start capture");if(status!=null)status.setText(reason);}
    private void poll(){if(!foreground||!enabled||logs||busy||archive==null)return;if(!messages(web.getUrl())){stop("Left messaging page · capture off");return;}final int token=generation;busy=true;
        web.evaluateJavascript(script,raw->{busy=false;if(token!=generation||!enabled||!foreground||logs||!messages(web.getUrl()))return;
            try{if(raw==null||raw.length()>5_000_000)throw new IllegalStateException();JSONObject result=new JSONObject(raw);String state=result.optString("status");String conversation=result.optString("conversation");if(!state.equals("ready")||conversation.isEmpty()||conversation.length()>256){status.setText(state.equals("no-supported-messages")?"Capture on · no supported messages":"Capture on · page adapter not matched");return;}JSONArray rows=result.getJSONArray("messages");captured+=archive.ingest(account,conversation,rows);status.setText("Capture on · "+captured+" new local events this session");}
            catch(Exception e){stop("Capture stopped · archive or adapter error / limit");}
        });
    }
    private void showLogs(boolean value){if(value==logs)return;logs=value;if(value){stop("Capture off · local archive");web.setVisibility(View.GONE);archivePage.setVisibility(View.VISIBLE);render();}else{archivePage.setVisibility(View.GONE);web.setVisibility(View.VISIBLE);status.setText("Capture off · open a conversation");}}
    private void render(){if(entries==null)return;entries.removeAllViews();if(archive==null){entries.addView(text("Archive unavailable",16));return;}try{JSONArray a=archive.snapshot();String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);int shown=0;for(int i=a.length()-1;i>=0;i--){JSONObject e=a.getJSONObject(i);String body=e.optString("text"), header=e.optString("account")+" / chat "+e.optString("conversation");String kind=e.optString("kind");String display=kind.equals("recalled")?"Recall marker observed for message "+e.optString("id"):body;if(!(header+" "+display+" "+e.optString("id")).toLowerCase(Locale.ROOT).contains(q))continue;
        LinearLayout card=vertical();card.setPadding(dp(12),dp(10),dp(12),dp(10));card.setBackgroundColor(0xff242631);TextView h=text(header,12);h.setTextColor(0xff25f4ee);card.addView(h);TextView t=text(display,16);t.setTextIsSelectable(true);if(kind.equals("recalled"))t.setTextColor(0xffff8490);card.addView(t);TextView sub=text("Message "+e.optString("id")+" · observed "+DateFormat.getDateTimeInstance().format(new Date(e.optLong("observedAt"))),11);sub.setTextColor(0xffaeb4c2);card.addView(sub);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(8);entries.addView(card,p);if(++shown>=300)break;}
        if(shown==0)entries.addView(text("No matching local events. Capture must be explicitly enabled in Chats.",15));else if(shown>=300)entries.addView(text("Showing up to 300 results. Search to narrow.",13));}catch(Exception e){entries.addView(text("Cannot read archive",15));}}
    private void settings(){stop("Capture off · settings");new AlertDialog.Builder(this).setTitle("TikLog settings").setItems(new String[]{"About & privacy","Reload TikTok messages","Clear local archive","Sign out / clear web session"},(d,n)->{if(n==0)new AlertDialog.Builder(this).setTitle("About TikLog").setMessage("Unofficial alpha. Captures supported rendered text only, in the foreground, after consent. No private API or credential extraction. Archive encrypted with Android Keystore AES-GCM. Recall markers are not inferred from missing rows. No cloud sync. Logging may conflict with TikTok rules; respect privacy. Web login compatibility and DOM support are unverified.").setPositiveButton("OK",null).show();else if(n==1){showLogs(false);web.loadUrl(URL);}else if(n==2)confirmClear(false);else confirmClear(true);}).show();}
    private void confirmClear(boolean session){new AlertDialog.Builder(this).setTitle(session?"Clear web session?":"Delete local archive?").setMessage(session?"This removes WebView cookies and site storage. The encrypted archive remains unless cleared separately.":"This deletes all locally archived message events. This cannot be undone in the app.").setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,w)->{if(session){web.stopLoading();CookieManager.getInstance().removeAllCookies(ok->{CookieManager.getInstance().flush();WebStorage.getInstance().deleteAllData();web.clearCache(true);web.clearHistory();showLogs(false);web.loadUrl(URL);});}else if(archive!=null){archive.clear();render();status.setText("Local archive cleared");}}).show();}
    @Override protected void onResume(){super.onResume();foreground=true;if(web!=null)web.onResume();handler.removeCallbacks(tick);handler.post(tick);}
    @Override protected void onPause(){foreground=false;handler.removeCallbacks(tick);stop("Capture off · app paused");if(web!=null)web.onPause();super.onPause();}
    @Override protected void onDestroy(){handler.removeCallbacks(tick);if(web!=null){web.stopLoading();web.destroy();}super.onDestroy();}
    @Override public void onBackPressed(){if(logs){showLogs(false);}else if(web.canGoBack()){stop("Capture off · navigation");web.goBack();}else super.onBackPressed();}
}
