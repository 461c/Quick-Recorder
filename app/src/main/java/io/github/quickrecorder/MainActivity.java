package io.github.quickrecorder;

import android.app.StatusBarManager;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends AppCompatActivity {
    private static final int IMPORT=200, EXPORT_JSON=201, EXPORT_MD=202;
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("MM-dd HH:mm:ss");
    private RecorderStore store;
    private LinearLayout content;
    private ScrollView scroll;
    private String selected;
    private int visible=50;
    private boolean transferring;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        WindowCompat.setDecorFitsSystemWindows(getWindow(),false);
        store=RecorderStore.get(this);
        if(state!=null){selected=state.getString("selected");visible=state.getInt("visible",50);}
        scroll=new ScrollView(this);scroll.setFillViewport(true);
        scroll.setBackgroundColor(getColor(R.color.background));
        content=column();content.setPadding(dp(20),dp(16),dp(20),dp(24));scroll.addView(content);setContentView(scroll);
        ViewCompat.setOnApplyWindowInsetsListener(scroll,(v,insets)->{
            Insets i=insets.getInsets(WindowInsetsCompat.Type.systemBars()|WindowInsetsCompat.Type.displayCutout()|WindowInsetsCompat.Type.ime());
            v.setPadding(i.left,i.top,i.right,i.bottom);return insets;
        });
        getOnBackPressedDispatcher().addCallback(this,new OnBackPressedCallback(true){
            @Override public void handleOnBackPressed(){if(selected!=null){selected=null;render();}else{setEnabled(false);getOnBackPressedDispatcher().onBackPressed();setEnabled(true);}}
        });
        render();handleIntent(getIntent());
    }
    @Override protected void onResume(){super.onResume();if(content!=null)render();}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);handleIntent(intent);}
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putString("selected",selected);out.putInt("visible",visible);}
    private void handleIntent(Intent intent){int slot=intent.getIntExtra("configureTile",0);intent.removeExtra("configureTile");if(slot>0&&slot<=3)scroll.post(()->chooseTile(slot));}
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private LinearLayout column(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private TextView text(String value,int size,boolean bold){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(getColor(R.color.ink));
        if(bold)t.setTypeface(null,Typeface.BOLD);t.setPadding(0,dp(6),0,dp(6));return t;
    }
    private void muted(LinearLayout parent,String value){TextView t=text(value,14,false);t.setTextColor(getColor(R.color.muted));parent.addView(t);}
    private LinearLayout card(){
        MaterialCardView card=new MaterialCardView(this);card.setRadius(dp(24));card.setCardElevation(0);
        card.setCardBackgroundColor(getColor(R.color.surface));card.setStrokeWidth(dp(1));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(8),0,dp(8));content.addView(card,lp);
        LinearLayout body=column();body.setPadding(dp(18),dp(12),dp(18),dp(14));card.addView(body);return body;
    }
    private MaterialButton button(LinearLayout parent,String label,boolean filled,Runnable action){
        MaterialButton b=new MaterialButton(this,null,filled?com.google.android.material.R.attr.materialButtonStyle:com.google.android.material.R.attr.materialButtonOutlinedStyle);
        b.setText(label);b.setAllCaps(false);b.setMinHeight(dp(52));b.setOnClickListener(v->action.run());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(4),0,dp(4));parent.addView(b,lp);return b;
    }
    private void message(String value){if(!isFinishing()&&!isDestroyed())Snackbar.make(scroll,value,Snackbar.LENGTH_LONG).show();}
    private void render(){
        if(selected!=null&&store.recorder(selected)==null)selected=null;
        content.removeAllViews();
        if(selected==null)home();else detail(store.recorder(selected));
    }
    private void stats(LinearLayout body,RecorderStore.Stats s){
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER);
        String[] labels={"今日","近 7 天","全部"};long[] values={s.today(),s.week(),s.total()};
        for(int i=0;i<3;i++){
            LinearLayout cell=column();TextView count=text(""+values[i],28,true);count.setGravity(Gravity.CENTER);cell.addView(count);
            TextView label=text(labels[i],12,false);label.setGravity(Gravity.CENTER);label.setTextColor(getColor(R.color.muted));cell.addView(label);
            row.addView(cell,new LinearLayout.LayoutParams(0,-2,1));
        }body.addView(row);
    }
    private void home(){
        muted(content,"QUICK RECORDER  /  随手留下这一刻");content.addView(text("瞬记",36,true));
        LinearLayout summary=card();stats(summary,store.stats(null));muted(summary,"每一次点击，都会自动保存时间。");
        button(content,"＋  新建记录器",true,()->editRecorder(null));
        List<RecorderStore.Recorder> recorders=store.recorders();
        if(recorders.isEmpty()){
            LinearLayout empty=card();empty.addView(text("从一件小事开始",22,true));muted(empty,"喝水、运动、灵感、症状或工作中断……为不同目的创建独立记录器。");
        }
        for(RecorderStore.Recorder r:recorders){
            LinearLayout body=card();body.addView(text(r.name(),22,true));if(!r.purpose().isEmpty())muted(body,r.purpose());
            stats(body,store.stats(r.id()));
            button(body,"＋  记录一次",true,()->record(r));
            button(body,"查看记录与备注",false,()->{selected=r.id();visible=50;render();scroll.smoothScrollTo(0,0);});
        }
        LinearLayout tools=card();tools.addView(text("控制中心与数据",20,true));
        button(tools,"设置控制中心按钮",false,this::tiles);
        button(tools,"导入 JSON 备份",false,this::pickImport);
        button(tools,"导出备份 / 可读报告",false,this::pickExport);
        muted(tools,"本地保存，无账号、无网络权限。卸载前请导出 JSON 备份。今日和近 7 天按手机当前时区统计。");
    }
    private void detail(RecorderStore.Recorder r){
        button(content,"‹  所有记录器",false,()->{selected=null;render();});
        content.addView(text(r.name(),30,true));if(!r.purpose().isEmpty())muted(content,r.purpose());
        LinearLayout summary=card();stats(summary,store.stats(r.id()));button(summary,"＋  记录一次",true,()->record(r));
        button(content,"编辑名称、用途 / 删除记录器",false,()->editRecorder(r));
        muted(content,"记录时间 · "+ZoneId.systemDefault().getId()+"  /  新记录在前");
        List<RecorderStore.Entry> entries=store.entries(r.id(),visible+1,0);
        if(entries.isEmpty())muted(content,"还没有记录。点击上方按钮，保存第一刻。");
        for(int i=0;i<Math.min(visible,entries.size());i++){
            RecorderStore.Entry e=entries.get(i);LinearLayout body=card();
            body.addView(text(DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss").format(Instant.ofEpochMilli(e.time()).atZone(ZoneId.systemDefault())),18,true));
            muted(body,e.source().equals("tile")?"来自控制中心":"来自应用");
            TextView note=text(e.note().isEmpty()?"尚未添加备注":e.note(),16,false);note.setTextIsSelectable(true);body.addView(note);
            button(body,"补充 / 编辑备注",false,()->editNote(e,false));
            button(body,"删除这次点击",false,()->new MaterialAlertDialogBuilder(this).setTitle("删除这条记录？").setMessage("可用于移除误触。删除后统计会同步减少。")
                .setNegativeButton("保留",null).setPositiveButton("删除",(d,w)->{store.deleteEntry(e.id());refresh();message("已删除，统计已更新");}).show());
        }
        if(entries.size()>visible)button(content,"再显示 50 条",false,()->{visible+=50;render();});
    }
    private TextInputEditText input(LinearLayout parent,String hint,String value,int limit,boolean multiline){
        TextInputLayout layout=new TextInputLayout(this);layout.setHint(hint);layout.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        TextInputEditText edit=new TextInputEditText(layout.getContext());edit.setText(value);edit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(limit)});
        edit.setInputType(InputType.TYPE_CLASS_TEXT|(multiline?InputType.TYPE_TEXT_FLAG_MULTI_LINE:InputType.TYPE_TEXT_FLAG_CAP_SENTENCES));
        if(multiline){edit.setMinLines(3);edit.setMaxLines(8);}layout.addView(edit,new ViewGroup.LayoutParams(-1,-2));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(dp(24),dp(12),dp(24),0);parent.addView(layout,lp);return edit;
    }
    private String value(TextInputEditText e){return e.getText()==null?"":e.getText().toString();}
    private void editRecorder(RecorderStore.Recorder r){
        LinearLayout form=column();TextInputEditText name=input(form,"名称（必填）",r==null?"":r.name(),80,false);
        TextInputEditText purpose=input(form,"用途（选填）",r==null?"":r.purpose(),500,true);
        MaterialAlertDialogBuilder builder=new MaterialAlertDialogBuilder(this).setTitle(r==null?"新建记录器":"编辑记录器").setView(form)
            .setNegativeButton("取消",null).setPositiveButton("保存",null);
        if(r!=null)builder.setNeutralButton("删除记录器",(d,w)->new MaterialAlertDialogBuilder(this).setTitle("删除“"+r.name()+"”？")
            .setMessage("将永久删除该记录器及全部 "+store.stats(r.id()).total()+" 条记录，并解除控制中心绑定。建议先导出备份。")
            .setNegativeButton("取消",null).setPositiveButton("全部删除",(x,y)->{store.deleteRecorder(r.id());selected=null;refresh();}).show());
        androidx.appcompat.app.AlertDialog dialog=builder.create();dialog.setOnShowListener(d->dialog.getButton(-1).setOnClickListener(v->{
            if(value(name).trim().isEmpty()){name.setError("请输入名称");return;}
            try{store.saveRecorder(r==null?null:r.id(),value(name),value(purpose));dialog.dismiss();refresh();}catch(RuntimeException e){message("保存失败："+e.getMessage());}
        }));dialog.show();
    }
    private void record(RecorderStore.Recorder r){
        try{RecorderStore.Entry e=store.record(r.id(),"app");refresh();editNote(e,true);}
        catch(RuntimeException e){message("保存失败："+e.getMessage());}
    }
    private void editNote(RecorderStore.Entry e,boolean justCreated){
        LinearLayout form=column();TextInputEditText note=input(form,"备注（选填，可稍后补充）",e.note(),20000,true);
        MaterialAlertDialogBuilder b=new MaterialAlertDialogBuilder(this).setTitle(justCreated?"已记录 · "+TIME.format(Instant.ofEpochMilli(e.time()).atZone(ZoneId.systemDefault())):"编辑备注")
            .setView(form).setNegativeButton(justCreated?"稍后补充":"取消",null).setPositiveButton("保存备注",(d,w)->{
                try{store.note(e.id(),value(note));refresh();}catch(RuntimeException err){message("保存失败："+err.getMessage());}
            });
        if(justCreated)b.setNeutralButton("撤销这次点击",(d,w)->{store.deleteEntry(e.id());refresh();message("已撤销");});
        b.show();
    }
    private void refresh(){RecorderTileService.refresh(this);render();}
    private void tiles(){
        String[] labels=new String[3];for(int i=1;i<=3;i++){RecorderStore.Recorder r=store.bound(i);labels[i-1]="按钮 "+i+" · "+(r==null?"尚未绑定":r.name());}
        new MaterialAlertDialogBuilder(this).setTitle("控制中心按钮").setItems(labels,(d,w)->chooseTile(w+1))
            .setPositiveButton("使用说明",(d,w)->new MaterialAlertDialogBuilder(this).setTitle("点击即记，稍后补充")
                .setMessage("1. 为按钮选择记录器。\n2. 在系统提示中允许添加。也可下拉控制中心，编辑磁贴并添加“瞬记 1 / 2 / 3”。\n3. 每点一次即保存时间，无需打开应用；锁屏时先解锁。\n4. 在应用内查看记录，补充备注或删除误触。\n\n首页可创建多个记录器；系统提供 3 个可独立绑定的快捷磁贴。部分厂商会显示原始按钮名称，具体外观由系统决定。")
                .setPositiveButton("知道了",null).show()).setNegativeButton("关闭",null).show();
    }
    private void chooseTile(int slot){
        List<RecorderStore.Recorder> rs=store.recorders();
        if(rs.isEmpty()){message("请先新建一个记录器，再绑定控制中心按钮");return;}
        String[] labels=new String[rs.size()+1];for(int i=0;i<rs.size();i++)labels[i]=rs.get(i).name();labels[rs.size()]="解除绑定";
        new MaterialAlertDialogBuilder(this).setTitle("按钮 "+slot+" 记录什么？").setItems(labels,(d,w)->{
            store.bind(slot,w==rs.size()?null:rs.get(w).id());refresh();
            if(w==rs.size()){message("已解除绑定；可在控制中心编辑界面移除按钮");return;}
            StatusBarManager manager=getSystemService(StatusBarManager.class);
            if(manager==null){message("请下拉控制中心，手动添加瞬记按钮");return;}
            try{manager.requestAddTileService(new ComponentName(this,RecorderTileService.type(slot)),rs.get(w).name(),Icon.createWithResource(this,R.drawable.ic_record),getMainExecutor(),result->{
                if(result==StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED||result==StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED)message("绑定完成，点击控制中心按钮即可记录");
                else message("已保存绑定；可在控制中心编辑界面手动添加“瞬记 "+slot+"”");
            });}catch(RuntimeException e){message("绑定已保存，请在控制中心手动添加瞬记按钮");}
        }).setNegativeButton("取消",null).show();
    }
    @SuppressWarnings("deprecation") private void pickImport(){
        if(transferring){message("正在处理文件，请稍候");return;}
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);
        try{startActivityForResult(intent,IMPORT);}catch(RuntimeException e){message("没有可用的系统文件选择器");}
    }
    private void pickExport(){
        if(transferring){message("正在处理文件，请稍候");return;}
        new MaterialAlertDialogBuilder(this).setTitle("导出全部记录器").setItems(new String[]{"JSON 备份 · 可阅读、可恢复","Markdown 报告 · 含时间、备注与统计"},(d,w)->createExport(w==0?EXPORT_JSON:EXPORT_MD)).setNegativeButton("取消",null).show();
    }
    @SuppressWarnings("deprecation") private void createExport(int code){
        String suffix=code==EXPORT_JSON?"json":"md";
        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType(code==EXPORT_JSON?"application/json":"text/markdown").putExtra(Intent.EXTRA_TITLE,"quick-recorder-"+java.time.LocalDateTime.now().format(DateTimeFormatter.ofPattern("uuuuMMdd-HHmmss"))+"."+suffix);
        try{startActivityForResult(intent,code);}catch(RuntimeException e){message("没有可用的系统文件选择器");}
    }
    @Override @SuppressWarnings("deprecation") protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();if(request!=IMPORT&&request!=EXPORT_JSON&&request!=EXPORT_MD)return;
        transferring=true;message("正在处理文件…");
        IO.execute(()->{
            try{
                if(request==IMPORT){
                    String json;try(InputStream input=getContentResolver().openInputStream(uri)){
                        if(input==null)throw new IllegalArgumentException("无法打开文件");
                        ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;
                        while((n=input.read(buf))!=-1){if(bytes.size()+n>32*1024*1024)throw new IllegalArgumentException("文件超过 32 MiB，请拆分后导入");bytes.write(buf,0,n);}
                        json=bytes.toString(StandardCharsets.UTF_8.name());
                    }
                    JSONObject backup=new JSONObject(json.startsWith("\uFEFF")?json.substring(1):json);BackupCodec.validate(backup);
                    runOnUiThread(()->{transferring=false;if(isDestroyed()||isFinishing())return;
                        try{new MaterialAlertDialogBuilder(this).setTitle("合并导入？").setMessage("备份含 "+backup.getJSONArray("recorders").length()+" 个记录器、"+backup.getJSONArray("entries").length()+" 条记录。\n\n相同 ID 不重复计数；保留本机名称与备注。旧备份中的已删除记录会重新导入。控制中心绑定保留本机设置。")
                            .setNegativeButton("取消",null).setPositiveButton("导入",(d,w)->merge(backup)).show();}catch(Exception e){message("导入失败："+e.getMessage());}
                    });
                }else{
                    JSONObject backup=store.backup();String output=request==EXPORT_JSON?backup.toString(2)+"\n":BackupCodec.markdown(backup);
                    try(OutputStream stream=getContentResolver().openOutputStream(uri,"wt")){
                        if(stream==null)throw new IllegalArgumentException("无法写入文件");stream.write(output.getBytes(StandardCharsets.UTF_8));
                    }
                    runOnUiThread(()->{transferring=false;message("已导出到所选文件");});
                }
            }catch(Exception e){runOnUiThread(()->{transferring=false;message((request==IMPORT?"导入失败，数据未更改：":"导出失败，请重试：")+e.getMessage());});}
        });
    }
    private void merge(JSONObject backup){
        transferring=true;IO.execute(()->{try{int[] count=store.importBackup(backup);runOnUiThread(()->{transferring=false;if(!isDestroyed()){refresh();message("导入完成：新增 "+count[0]+" 个记录器、"+count[1]+" 条记录");}});}
            catch(Exception e){runOnUiThread(()->{transferring=false;message("导入失败，已回滚："+e.getMessage());});}});
    }
}
