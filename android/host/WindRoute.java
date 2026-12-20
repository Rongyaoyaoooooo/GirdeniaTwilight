package local.rgdds;
import android.app.*;
import android.content.*;
import android.net.Uri;
public class WindRoute extends AppComponentFactory {
 public static boolean matches(Intent i){
  return twilight(i)||matches(i,"塞尔达传说 风之律动 HD.cci");
 }
 private static boolean twilight(Intent i){
  return matches(i,"塞尔达传说 黄昏公主 HD.cci");
 }
 private static boolean matches(Intent i,String suffix){
  if(i==null)return false;

  for(String path:new String[]{i.getDataString(), i.getStringExtra("GamePath"), i.getStringExtra("ddsTitle")}){
   if(path!=null && suffix.equals(new java.io.File(Uri.decode(path)).getName()))return true;
  }
  return false;
 }
 @Override public Activity instantiateActivity(ClassLoader cl,String name,Intent i)throws InstantiationException,IllegalAccessException,ClassNotFoundException{
  if(name.equals("org.citra.citra_emu.activities.EmulationActivity") && matches(i))return new Launch();
  return super.instantiateActivity(cl,name,i);
 }
 public static class Launch extends Activity {
  private void enter() {
   try {
    android.util.Log.i("WindRoute","forward from task "+getTaskId());
    boolean tp=twilight(getIntent());
    Intent next=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClassName(tp?"org.girdenia.twilight":"org.wwhdrecomp.dds",tp?"org.girdenia.twilight.TwilightActivity":"org.wwhdrecomp.app.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
    next.putExtra("ddsCci",true);
    startActivity(next,ActivityOptions.makeBasic().setLaunchDisplayId(0).toBundle());
   }catch(ActivityNotFoundException e){android.widget.Toast.makeText(this,"请先安装对应的 HD 游戏",1).show();finishAndRemoveTask();}
  }
  public void onCreate(android.os.Bundle b){
   super.onCreate(b);
   enter();
  }
  protected void onNewIntent(Intent i) {
   super.onNewIntent(i);
   if(matches(i) && twilight(i)==twilight(getIntent())){setIntent(i);enter();}
   else android.widget.Toast.makeText(this,"请先关闭当前游戏",0).show();
  }
  protected void onRestart(){super.onRestart();enter();}
 }
}
