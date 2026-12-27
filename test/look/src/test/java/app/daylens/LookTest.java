package app.daylens;
import android.app.Activity; import android.content.Context; import android.graphics.*; import android.util.SizeF; import android.view.*; import android.widget.*;
import java.io.*; import java.time.LocalDate; import java.util.Random;
import org.json.*; import org.junit.*; import org.junit.runner.RunWith;
import org.robolectric.*; import org.robolectric.annotation.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34) @GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class LookTest {
  static final long M=60000L, H=60*M;
  Context c; 
  void names() { String[][] n={{"com.instagram.android","Instagram"},{"com.whatsapp","WhatsApp"},{"com.google.android.youtube","YouTube"},{"com.duolingo","Duolingo"},{"notion.id","Notion"},{"com.android.chrome","Chrome"}};
    for(String[] x:n){ android.content.pm.PackageInfo i=new android.content.pm.PackageInfo(); i.packageName=x[0]; i.applicationInfo=new android.content.pm.ApplicationInfo(); i.applicationInfo.packageName=x[0]; i.applicationInfo.nonLocalizedLabel=x[1]; org.robolectric.Shadows.shadowOf(c.getPackageManager()).installPackage(i);} }
  @Test public void refreshAndMood() throws Exception { c=RuntimeEnvironment.getApplication();
    var u=org.robolectric.Shadows.shadowOf(c.getSystemService(android.app.usage.UsageStatsManager.class)); long now=System.currentTimeMillis();
    u.addEvent("android",now-9*M,15); u.addEvent("android",now-9*M+5000,16);
    u.addEvent("android",now-8*M,15); u.addEvent("android",now-8*M,18); u.addEvent("com.whatsapp",now-7*M,1); u.addEvent("com.whatsapp",now-4*M,2); u.addEvent("android",now-3*M,16);
    java.util.concurrent.CountDownLatch l=new java.util.concurrent.CountDownLatch(1); Refresher.start(c,l::countDown); Assert.assertTrue(l.await(20,java.util.concurrent.TimeUnit.SECONDS));
    JSONObject d=Store.day(c,LocalDate.now()); System.out.println("REFRESHED "+d);
    Assert.assertEquals(1,d.getInt("opens")); Assert.assertEquals(1,d.getInt("checks")); Assert.assertEquals(3*M,d.getLong("total"));
    android.content.Intent i=new android.content.Intent(c,PhoneWidget.class).setAction(PhoneWidget.MOOD).putExtra("mood",4);
    new PhoneWidget().onReceive(c,i); Assert.assertEquals(4,Store.day(c,LocalDate.now()).getInt("mood"));
    new PhoneWidget().onReceive(c,i); Assert.assertFalse(Store.day(c,LocalDate.now()).has("mood")); Assert.assertEquals(1,Store.day(c,LocalDate.now()).getInt("opens")); }
  void texts(View v, java.util.List<TextView> o){ if(v instanceof TextView t) o.add(t); if(v instanceof ViewGroup g) for(int i=0;i<g.getChildCount();i++) texts(g.getChildAt(i),o); }
  @Test public void addButtons() throws Exception { c=RuntimeEnvironment.getApplication(); var w=org.robolectric.Shadows.shadowOf(android.appwidget.AppWidgetManager.getInstance(c)); w.setRequestPinAppWidgetSupported(true);
    MainActivity m=Robolectric.buildActivity(MainActivity.class).setup().get(); m.show(2); var o=new java.util.ArrayList<TextView>(); texts(m.findViewById(android.R.id.content),o); int n=0;
    for(TextView t:o) if(t instanceof Button && t.getText().toString().startsWith("Add ")){ n++; t.performClick(); System.out.println("BUTTON "+t.getText()+" -> "+android.appwidget.AppWidgetManager.getInstance(c).getAppWidgetIds(new android.content.ComponentName(c,PhoneWidget.class)).length); } Assert.assertEquals(1,n); }
  void fill() { names();  Random r=new Random(4); LocalDate t=LocalDate.now();
    for(int i=90;i>=0;i--){ final int k=i; long s=Refresher.start(t.minusDays(i)); Store.update(c,t.minusDays(i),d->{
      JSONObject a=new JSONObject(); a.put("com.instagram.android",(30+r.nextInt(50)+k/3)*M).put("com.whatsapp",38*M).put("com.google.android.youtube",24*M).put("com.duolingo",21*M).put("notion.id",17*M).put("com.android.chrome",9*M).put("com.sec.calculator",1*M).put("com.sec.clock",2*M);
      long sum=0; for(java.util.Iterator<String> q=a.keys();q.hasNext();) sum+=a.getLong(q.next());
      d.put("apps",a).put("total",sum).put("opens",47+r.nextInt(20)).put("checks",31+r.nextInt(9)).put("autopilot",6+r.nextInt(5));
      JSONArray ss=new JSONArray(); long x=s+7*H; while(x<s+20*H){ long e=x+(1+r.nextInt(14))*M; ss.put(new JSONArray().put(x).put(e)); x=e+(8+r.nextInt(70))*M;} d.put("sessions",ss);
      long b=s-25*M; JSONArray st=new JSONArray(); int[] ty={4,5,4,6,4,5,4,1,4,6,4,5,6,4,6}; long y=b; long sl=0; for(int q:ty){ long z=y+(q==1?6:20+r.nextInt(18))*M; st.put(new JSONArray().put(y).put(z).put(q)); if(q!=1) sl+=z-y; y=z; }
      d.put("asleep",sl).put("sleepStart",b).put("sleepEnd",y).put("stages",st).put("lastUse",b-(15+r.nextInt(50))*M).put("steps",8432+r.nextInt(3000)).put("calories",2100+r.nextInt(500)).put("exercise",(25+r.nextInt(50))*M).put("resting",56+r.nextInt(4)).put("mood",3+r.nextInt(3)); }); } }
  void shot(View v,int w,int h,String n) throws Exception { float d=Art.density(c); int W=Math.round(w*d),HH=Math.round(h*d);
    v.measure(View.MeasureSpec.makeMeasureSpec(W,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(HH,View.MeasureSpec.EXACTLY)); v.layout(0,0,W,HH);
    clip(v,HH,n,0);
    Bitmap b=Bitmap.createBitmap(W,HH,Bitmap.Config.ARGB_8888); v.draw(new Canvas(b)); try(FileOutputStream o=new FileOutputStream("shots/"+n+".png")){ b.compress(Bitmap.CompressFormat.PNG,100,o);} }
  void clip(View v,int H,String n,int top){ if(v.getVisibility()!=0||v instanceof ScrollView&&n.endsWith("-phone")) return; if(top+v.getHeight()>H||top<0) System.out.println("CLIPPED "+n+": "+v.getClass().getSimpleName()+" "+top+".."+(top+v.getHeight())+" of "+H);
    if(v instanceof TextView t && t.getLayout()!=null && t.getLineCount()>0 && t.getLayout().getEllipsisCount(0)>0) System.out.println("ELLIPSIS "+n+": "+t.getText());
    if(v instanceof ViewGroup g) for(int i=0;i<g.getChildCount();i++) clip(g.getChildAt(i),H,n,top+g.getChildAt(i).getTop()); }
  void all(String tag) throws Exception { Activity a=Robolectric.buildActivity(Activity.class).create().get(); int[][] z={{56,56},{68,68},{124,56},{154,68}};
    for(int i=0;i<4;i++){ FrameLayout f=new FrameLayout(a); f.setBackgroundColor(0xFF3B4A5C); f.addView(Widgets.lock(c,i<2).apply(a,f)); shot(f,z[i][0],z[i][1],tag+"-lock"+i); }
    for(int p=1;p<4;p++) for(int i=0;i<4;i++){ Store.prefs(c).edit().putInt("lockPage",p).putLong("lockPageAt",System.currentTimeMillis()).commit(); FrameLayout f=new FrameLayout(a); f.setBackgroundColor(0xFF3B4A5C); f.addView(Widgets.lock(c,i<2).apply(a,f)); shot(f,z[i][0],z[i][1],tag+"-lock"+i+"-p"+p); }
    Store.prefs(c).edit().remove("lockPageAt").commit();
    { FrameLayout f=new FrameLayout(a); f.setBackgroundColor(0xFF3B4A5C); LayoutInflater.from(a).inflate(R.layout.lock_rectangle_preview,f); shot(f,154,68,tag+"-lockpre"); }
    { var gc=Robolectric.buildActivity(GlanceActivity.class).setup(); var g=gc.get(); View v=g.findViewById(R.id.glance_root); ((ViewGroup)v.getParent()).removeView(v); v.setBackgroundColor(0xFF3B4A5C); shot(v,392,850,tag+"-glance-phone"); shot(v,392,1120,tag+"-glance"); gc.pause().stop().destroy(); }
    int[][] real={{150,95},{160,135},{270,95},{270,135},{270,180},{270,300},{345,390}};
    for(int i=0;i<7;i++){ FrameLayout f=new FrameLayout(a); f.addView(Widgets.home(c,Widgets.HOME[i]).apply(a,f)); shot(f,real[i][0],real[i][1],tag+"-home"+i); }
    FrameLayout f=new FrameLayout(a); f.addView(Widgets.home(c,Widgets.HOME[5]).apply(a,f)); shot(f,345,310,tag+"-std"); }
  @Test @Config(qualifiers="w392dp-h850dp-notnight-440dpi") public void light() throws Exception { c=RuntimeEnvironment.getApplication(); all("empty"); fill(); all("light"); pages("light"); }
  @Test @Config(qualifiers="w392dp-h850dp-night-440dpi") public void dark() throws Exception { c=RuntimeEnvironment.getApplication(); fill(); all("dark"); pages("dark"); }
  void charts(View v, java.util.List<Chart> o){ if(v instanceof Chart t) o.add(t); if(v instanceof ViewGroup g) for(int i=0;i<g.getChildCount();i++) charts(g.getChildAt(i),o); }
  void pages(String tag) throws Exception { String[] act={MainActivity.PHONE,MainActivity.HEALTH,MainActivity.PHONE,MainActivity.PHONE,"set"}; int[] range={0,0,1,2,0};
    for(int k=0;k<5;k++){ Store.prefs(c).edit().putInt("range",range[k]).commit(); MainActivity m=Robolectric.buildActivity(MainActivity.class,new android.content.Intent(act[k])).setup().get(); if(k==4) m.show(2);
      View v=((ViewGroup)((ViewGroup)m.findViewById(android.R.id.content)).getChildAt(0)).getChildAt(0); ((ViewGroup)v.getParent()).removeView(v); v.setBackgroundColor(c.getColor(R.color.surface));
      shot(v,392,k==4?1080:k==1?2050:2170,"tmp"); var o=new java.util.ArrayList<Chart>(); charts(v,o); if(o.size()>1){ tap(o.get(0),0.55f); tap(o.get(1),0.98f); System.out.println("CHART "+o.get(0).getContentDescription()); } shot(v,392,k==4?1080:k==1?2050:2170,tag+"-page"+k); } }
  void tap(View v,float at){ long t=android.os.SystemClock.uptimeMillis(); for(int a:new int[]{0,1}){ MotionEvent e=MotionEvent.obtain(t,t,a,v.getWidth()*at,v.getHeight()/2f,0); v.dispatchTouchEvent(e); e.recycle(); } }
  @Test public void lockTap() throws Exception { c=RuntimeEnvironment.getApplication(); Activity a=Robolectric.buildActivity(Activity.class).create().get(); var app=org.robolectric.Shadows.shadowOf((android.app.Application)c);
    for(boolean on:new boolean[]{true,false}) for(boolean k:new boolean[]{true,false}){ Store.prefs(c).edit().putBoolean("glance",on).commit(); FrameLayout f=new FrameLayout(a); f.addView(Widgets.lock(c,k).apply(a,f)); f.findViewById(R.id.lock_root).performClick(); org.robolectric.shadows.ShadowLooper.runUiThreadTasks(); Assert.assertEquals((on?GlanceActivity.class:MainActivity.class).getName(),app.getNextStartedActivity().getComponent().getClassName()); }
    var g=Robolectric.buildActivity(GlanceActivity.class).setup().get(); g.findViewById(R.id.glance_card).performClick(); Assert.assertFalse(g.isFinishing()); g.findViewById(R.id.glance_open).performClick(); Assert.assertTrue(g.isFinishing()); }
  void after(int ms) throws Exception { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(ms,java.util.concurrent.TimeUnit.MILLISECONDS); }
  @Test public void blockedCardTurnsPage() throws Exception { c=RuntimeEnvironment.getApplication(); fill(); var k=org.robolectric.Shadows.shadowOf(c.getSystemService(android.app.KeyguardManager.class)); k.setKeyguardLocked(true);
    Activity a=Robolectric.buildActivity(Activity.class).create().get(); String[] want={"Instagram","sleep","quick checks"};
    for(int i=0;i<3;i++){ GlanceActivity.shownAt=-1; new LockTap().onReceive(c,new android.content.Intent()); Assert.assertEquals(i,LockTap.page(c)); after(1100); Assert.assertEquals(i+1,LockTap.page(c)); Assert.assertEquals(LockTap.PAGE,Store.prefs(c).getString("tapResult",""));
      FrameLayout f=new FrameLayout(a); f.addView(Widgets.lock(c,false).apply(a,f)); Assert.assertEquals(want[i],((TextView)f.findViewById(R.id.lock_name1)).getText().toString()); }
    new LockTap().onReceive(c,new android.content.Intent()); after(1100); Assert.assertEquals(0,LockTap.page(c));
    new LockTap().onReceive(c,new android.content.Intent()); Robolectric.buildActivity(GlanceActivity.class).setup(); after(1100); Assert.assertEquals(0,LockTap.page(c)); Assert.assertEquals(LockTap.CARD,Store.prefs(c).getString("tapResult",""));
    k.setKeyguardLocked(false); new LockTap().onReceive(c,new android.content.Intent()); after(1100); Assert.assertEquals(LockTap.UNLOCKED,Store.prefs(c).getString("tapResult","")); }
  @Test public void glanceDetails() throws Exception { c=RuntimeEnvironment.getApplication(); fill(); var g=Robolectric.buildActivity(GlanceActivity.class).setup().get();
    Assert.assertEquals(5,((ViewGroup)g.findViewById(R.id.apps)).getChildCount()); String[] want={"Screen time","Opens","Sleep","Steps","Calories","Active"};
    for(int i=0;i<6;i++){ ((ViewGroup)g.findViewById(R.id.picks)).getChildAt(i).performClick(); View v=((ViewGroup)g.findViewById(R.id.chart)).getChildAt(0); Assert.assertTrue(v instanceof Chart); Assert.assertTrue(""+v.getContentDescription(),(""+v.getContentDescription()).startsWith(want[i])); }
    var o=new java.util.ArrayList<TextView>(); texts(g.findViewById(R.id.glance_root),o); for(TextView t:o) Assert.assertFalse(t.getText().toString().toLowerCase().contains("mood")); Assert.assertFalse(g.isFinishing()); }
  @Test public void health() throws Exception { c=RuntimeEnvironment.getApplication(); LocalDate t=LocalDate.now(); JSONObject d=new JSONObject();
    Assert.assertEquals("\u2013",Widgets.healthNumbers(c,d)[3]); Assert.assertEquals("\u2013",Widgets.healthNumbers(c,d)[2]);
    d.put("exercise",30*M).put("activeCalories",412); Assert.assertEquals("30m",Widgets.healthNumbers(c,d)[3]); Store.update(c,t,q->q.put("activeCalories",412)); Assert.assertEquals("412",Widgets.healthNumbers(c,d)[2]);
    d.put("intensity",48*M).put("calories",2300); Assert.assertEquals("48m",Widgets.healthNumbers(c,d)[3]); Store.update(c,t,q->q.put("calories",2300)); Assert.assertEquals(Widgets.number(2300),Widgets.healthNumbers(c,d)[2]); }
  @Test public void navigation() throws Exception { c=RuntimeEnvironment.getApplication(); Activity a=Robolectric.buildActivity(Activity.class).create().get(); FrameLayout f=new FrameLayout(a); f.addView(Widgets.home(c,Widgets.HOME[5]).apply(a,f)); var app=org.robolectric.Shadows.shadowOf((android.app.Application)c);
    f.findViewById(R.id.health_part).performClick(); android.content.Intent h=app.getNextStartedActivity(); Assert.assertEquals(MainActivity.HEALTH,h.getAction());
    f.findViewById(R.id.phone_part).performClick(); android.content.Intent q=app.getNextStartedActivity(); Assert.assertEquals(MainActivity.PHONE,q.getAction());
    Assert.assertEquals(android.content.pm.ActivityInfo.LAUNCH_SINGLE_TASK,c.getPackageManager().getActivityInfo(new android.content.ComponentName(c,MainActivity.class),0).launchMode);
    var ctl=Robolectric.buildActivity(MainActivity.class,h).setup(); Assert.assertEquals("Health",sel(ctl.get())); ctl.newIntent(q).resume(); Assert.assertEquals("Phone",sel(ctl.get())); ctl.newIntent(h).resume(); Assert.assertEquals("Health",sel(ctl.get()));
    ctl.get().onBackPressed(); Assert.assertTrue(ctl.get().isFinishing()); }
  String sel(MainActivity m){ var o=new java.util.ArrayList<TextView>(); texts(m.findViewById(android.R.id.content),o); for(TextView t:o) if(t.isSelected()) return t.getText().toString(); return ""; }
}
