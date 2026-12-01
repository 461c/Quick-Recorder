package io.github.quickrecorder;

import android.app.StatusBarManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.PopupMenu;
import androidx.coordinatorlayout.widget.CoordinatorLayout;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends AppCompatActivity {
    private static final int IMPORT=200, EXPORT_JSON=201, EXPORT_MD=202;
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private RecorderStore store;
    private CoordinatorLayout root;
    private LinearLayout content;
    private ScrollView scroll;
    private MaterialToolbar toolbar;
    private BottomNavigationView navigation;
    private ExtendedFloatingActionButton mainAction;
    private String selected;
    private int tab=R.id.nav_recorders,visible=50;
    private boolean transferring;
    private BottomSheetDialog editor;
    private TextInputEditText activeNote;
    private String activeEntry;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        WindowCompat.setDecorFitsSystemWindows(getWindow(),false);
        store=RecorderStore.get(this);
        if(state!=null){selected=state.getString("selected");visible=state.getInt("visible",50);tab=state.getInt("tab",R.id.nav_recorders);}
        root=new CoordinatorLayout(this);root.setBackgroundColor(getColor(R.color.background));
        LinearLayout shell=column(this);root.addView(shell,new CoordinatorLayout.LayoutParams(-1,-1));
        toolbar=new MaterialToolbar(this);toolbar.setBackgroundColor(getColor(R.color.background));toolbar.setTitleTextColor(getColor(R.color.ink));
        toolbar.setPadding(dp(8),0,dp(8),0);shell.addView(toolbar,new LinearLayout.LayoutParams(-1,dp(64)));
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);
        content=column(this);content.setPadding(dp(20),dp(8),dp(20),dp(112));scroll.addView(content);
        shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        navigation=new BottomNavigationView(this);navigation.setId(R.id.main_navigation);navigation.setBackgroundColor(getColor(R.color.background));
        navigation.getMenu().add(0,R.id.nav_recorders,0,"记录器").setIcon(R.drawable.ic_grid);
        navigation.getMenu().add(0,R.id.nav_timeline,1,"时间线").setIcon(R.drawable.ic_timeline);
        navigation.getMenu().add(0,R.id.nav_settings,2,"设置").setIcon(R.drawable.ic_settings);
        navigation.setSelectedItemId(tab);shell.addView(navigation,new LinearLayout.LayoutParams(-1,-2));
        navigation.setOnItemSelectedListener(item->{tab=item.getItemId();selected=null;visible=50;render();scroll.smoothScrollTo(0,0);return true;});
        mainAction=new ExtendedFloatingActionButton(this);mainAction.setId(R.id.main_action);mainAction.setIconResource(R.drawable.ic_add);
        CoordinatorLayout.LayoutParams fab=new CoordinatorLayout.LayoutParams(-2,-2);fab.gravity=Gravity.BOTTOM|Gravity.END;
        fab.setMargins(dp(20),dp(12),dp(20),dp(96));root.addView(mainAction,fab);
        setContentView(root);
        ViewCompat.setOnApplyWindowInsetsListener(root,(view,insets)->{
            Insets i=insets.getInsets(WindowInsetsCompat.Type.systemBars()|WindowInsetsCompat.Type.displayCutout());
            view.setPadding(i.left,i.top,i.right,i.bottom);return WindowInsetsCompat.CONSUMED;
        });
        getOnBackPressedDispatcher().addCallback(this,new OnBackPressedCallback(true){
            @Override public void handleOnBackPressed(){
                if(selected!=null){selected=null;render();}
                else if(tab!=R.id.nav_recorders)navigation.setSelectedItemId(R.id.nav_recorders);
                else {setEnabled(false);getOnBackPressedDispatcher().onBackPressed();setEnabled(true);}
            }
        });
        render();handleIntent(getIntent());
        if(state!=null&&state.getString("entryDraftId")!=null){
            RecorderStore.Entry e=store.entry(state.getString("entryDraftId"));
            if(e!=null)root.post(()->editNote(e,state.getString("entryDraft",e.note())));
        }
    }
    @Override protected void onResume(){super.onResume();if(content!=null)render();}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);handleIntent(intent);}
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);out.putString("selected",selected);out.putInt("tab",tab);out.putInt("visible",visible);
        if(activeEntry!=null&&activeNote!=null){out.putString("entryDraftId",activeEntry);out.putString("entryDraft",value(activeNote));}
    }
    @Override protected void onDestroy(){if(editor!=null)editor.dismiss();super.onDestroy();}
    private void handleIntent(Intent intent){
        int slot=intent.getIntExtra("configureTile",0);intent.removeExtra("configureTile");
        if(slot>0&&slot<=3)root.post(()->chooseTile(slot));
    }
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private int color(int attr){return MaterialColors.getColor(this,attr,"QuickRecorder");}
    private LinearLayout column(Context context){LinearLayout v=new LinearLayout(context);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private LinearLayout row(){LinearLayout v=new LinearLayout(this);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
    private TextView text(Context context,String value,int size,boolean bold){
        TextView t=new TextView(context);t.setText(value);t.setTextSize(size);t.setTextColor(getColor(R.color.ink));
        t.setIncludeFontPadding(false);if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        t.setLineSpacing(dp(3),1);return t;
    }
    private TextView text(String value,int size,boolean bold){return text(this,value,size,bold);}
    private void muted(LinearLayout parent,String value){
        TextView t=text(value,13,false);t.setTextColor(getColor(R.color.muted));t.setPadding(0,dp(6),0,dp(6));parent.addView(t);
    }
    private void heading(String title,String subtitle){
        TextView t=text(title,22,true);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(24),0,dp(8));content.addView(t,lp);
        if(subtitle!=null)muted(content,subtitle);
    }
    private LinearLayout card(int background){
        MaterialCardView card=new MaterialCardView(this);card.setRadius(dp(24));card.setCardElevation(0);card.setStrokeWidth(0);card.setCardBackgroundColor(background);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(6),0,dp(6));content.addView(card,lp);
        LinearLayout body=column(this);body.setPadding(dp(20),dp(20),dp(20),dp(20));card.addView(body);return body;
    }
    private LinearLayout card(){return card(getColor(R.color.surface));}
    private MaterialButton button(Context context,String label,boolean filled,Runnable action){
        MaterialButton b=new MaterialButton(context,null,filled?com.google.android.material.R.attr.materialButtonStyle:androidx.appcompat.R.attr.borderlessButtonStyle);
        b.setText(label);b.setAllCaps(false);b.setMinHeight(dp(48));b.setOnClickListener(v->action.run());return b;
    }
    private void message(String value){if(!isFinishing()&&!isDestroyed())Snackbar.make(root,value,Snackbar.LENGTH_LONG).setAnchorView(navigation).show();}
    private void render(){
        if(selected!=null&&store.recorder(selected)==null)selected=null;
        content.removeAllViews();toolbar.getMenu().clear();toolbar.setNavigationIcon(null);
        boolean detail=selected!=null;
        toolbar.setTitle(detail?store.recorder(selected).name():tab==R.id.nav_timeline?"时间线":tab==R.id.nav_settings?"设置":"瞬记");
        if(detail){
            toolbar.setNavigationIcon(R.drawable.ic_back);toolbar.setNavigationContentDescription("返回");toolbar.setNavigationOnClickListener(v->{selected=null;render();});
            MenuItem item=toolbar.getMenu().add("管理记录器");item.setIcon(R.drawable.ic_more);item.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
            item.setOnMenuItemClickListener(v->{editRecorder(store.recorder(selected));return true;});
        }
        mainAction.setVisibility(tab==R.id.nav_recorders||detail?View.VISIBLE:View.GONE);
        mainAction.setText(detail?"记录一次":"新建记录器");mainAction.setContentDescription(detail?"记录一次："+store.recorder(selected).name():"新建记录器");
        mainAction.setOnClickListener(v->{if(selected==null)editRecorder(null);else record(store.recorder(selected));});
        if(detail)detail(store.recorder(selected));else if(tab==R.id.nav_timeline)timeline();else if(tab==R.id.nav_settings)settings();else home();
    }
    private void summary(RecorderStore.Stats s){
        LinearLayout body=card(color(com.google.android.material.R.attr.colorPrimaryContainer));
        TextView label=text("今日记录",14,true);label.setTextColor(color(com.google.android.material.R.attr.colorOnPrimaryContainer));body.addView(label);
        LinearLayout numbers=row();TextView count=text(""+s.today(),64,true);count.setTextColor(label.getCurrentTextColor());
        numbers.addView(count,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout secondary=column(this);secondary.setPadding(dp(12),0,0,0);
        TextView week=text("近 7 天   "+s.week()+" 次",14,false),total=text("累计       "+s.total()+" 次",14,false);
        week.setTextColor(label.getCurrentTextColor());total.setTextColor(label.getCurrentTextColor());total.setPadding(0,dp(10),0,0);secondary.addView(week);secondary.addView(total);
        numbers.addView(secondary);body.addView(numbers);
    }
    private void home(){
        muted(content,LocalDate.now().format(DateTimeFormatter.ofPattern("M月d日  EEEE",Locale.CHINA)));
        summary(store.stats(null));
        List<RecorderStore.Recorder> rs=store.recorders();heading("我的记录器",rs.isEmpty()?"为想要留意的事，设一个按钮。":rs.size()+" 个记录器 · 点 ＋ 记一次，点卡片看记录");
        if(rs.isEmpty()){
            LinearLayout empty=card();empty.addView(text("从一件小事开始",24,true));
            muted(empty,"一杯水、一次散步、一个灵感。\n点击右下角，新建你的第一个记录器。");
        }
        for(RecorderStore.Recorder r:rs){
            RecorderStore.Stats s=store.stats(r.id());LinearLayout body=card();LinearLayout line=row();
            TextView avatar=text(r.name().substring(0,r.name().offsetByCodePoints(0,1)),20,true);avatar.setGravity(Gravity.CENTER);
            GradientDrawable circle=new GradientDrawable();circle.setShape(GradientDrawable.OVAL);circle.setColor(color(com.google.android.material.R.attr.colorSecondaryContainer));avatar.setBackground(circle);
            line.addView(avatar,new LinearLayout.LayoutParams(dp(44),dp(44)));
            LinearLayout words=column(this);words.setPadding(dp(14),0,dp(8),0);
            TextView name=text(r.name(),19,true);name.setMaxLines(2);name.setEllipsize(TextUtils.TruncateAt.END);words.addView(name);
            String desc=r.purpose().isEmpty()?"今日 "+s.today()+" 次 · 累计 "+s.total()+" 次":r.purpose();
            TextView caption=text(desc,12,false);caption.setTextColor(getColor(R.color.muted));caption.setMaxLines(1);caption.setEllipsize(TextUtils.TruncateAt.END);caption.setPadding(0,dp(5),0,0);words.addView(caption);
            if(!r.purpose().isEmpty()){TextView counts=text("今日 "+s.today()+" · 累计 "+s.total(),12,false);counts.setTextColor(getColor(R.color.muted));counts.setPadding(0,dp(4),0,0);words.addView(counts);}
            line.addView(words,new LinearLayout.LayoutParams(0,-2,1));
            MaterialButton plus=button(this,"",true,()->record(r));plus.setIconResource(R.drawable.ic_add);plus.setIconPadding(0);plus.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
            plus.setContentDescription("记录一次："+r.name());plus.setCornerRadius(dp(28));plus.setInsetTop(0);plus.setInsetBottom(0);plus.setPadding(dp(16),0,dp(16),0);
            line.addView(plus,new LinearLayout.LayoutParams(dp(56),dp(56)));body.addView(line);
            MaterialCardView card=(MaterialCardView)body.getParent();card.setContentDescription("查看记录："+r.name());card.setClickable(true);card.setFocusable(true);
            card.setOnClickListener(v->{selected=r.id();visible=50;render();scroll.smoothScrollTo(0,0);});
        }
    }
    private void detail(RecorderStore.Recorder r){
        if(!r.purpose().isEmpty())muted(content,r.purpose());summary(store.stats(r.id()));heading("记录", "时间自动保存 · 备注可随时补充");
        entries(store.entries(r.id(),visible+1,0),false);
    }
    private void timeline(){
        heading("每一次，都有迹可循", "所有记录器 · "+ZoneId.systemDefault().getId());entries(store.timeline(visible+1),true);
    }
    private void entries(List<RecorderStore.Entry> es,boolean showName){
        if(es.isEmpty()){LinearLayout body=card();body.addView(text("还没有记录",22,true));muted(body,"记录发生的时刻，之后再慢慢补充。");return;}
        String previous="";
        for(int i=0;i<Math.min(es.size(),visible);i++){
            RecorderStore.Entry e=es.get(i);var time=Instant.ofEpochMilli(e.time()).atZone(ZoneId.systemDefault());
            String day=time.toLocalDate().toString();if(!day.equals(previous)){
                String title=time.toLocalDate().equals(LocalDate.now())?"今天":time.format(DateTimeFormatter.ofPattern("M月d日"));
                muted(content,title);previous=day;
            }
            LinearLayout body=card();LinearLayout line=row();
            String title=time.format(DateTimeFormatter.ofPattern("HH:mm:ss"));
            if(showName){RecorderStore.Recorder r=store.recorder(e.recorderId());title=(r==null?"记录":r.name())+" · "+title;}
            TextView label=text(title,14,true);line.addView(label,new LinearLayout.LayoutParams(0,-2,1));
            MaterialButton more=button(this,"",false,()->{});more.setIconResource(R.drawable.ic_more);more.setIconPadding(0);more.setPadding(dp(12),0,dp(12),0);more.setMinWidth(0);more.setMinimumWidth(0);more.setContentDescription("更多操作："+e.id());
            more.setOnClickListener(v->{PopupMenu menu=new PopupMenu(this,more);menu.getMenu().add("编辑备注").setOnMenuItemClickListener(x->{editNote(e,e.note());return true;});
                menu.getMenu().add("删除记录").setOnMenuItemClickListener(x->{deleteEntry(e);return true;});menu.show();});
            line.addView(more,new LinearLayout.LayoutParams(dp(48),dp(48)));body.addView(line);
            TextView note=text(e.note().isEmpty()?"＋ 添加备注":e.note(),16,false);note.setTextColor(e.note().isEmpty()?color(androidx.appcompat.R.attr.colorPrimary):getColor(R.color.ink));note.setPadding(0,dp(6),0,dp(12));body.addView(note);
            muted(body,e.source().equals("tile")?"控制中心":"应用内记录");
            MaterialCardView card=(MaterialCardView)body.getParent();card.setContentDescription("编辑记录："+e.id());card.setOnClickListener(v->editNote(e,e.note()));card.setClickable(true);card.setFocusable(true);
        }
        if(es.size()>visible)content.addView(button(this,"加载更多",false,()->{visible+=50;render();}));
    }
    private void settings(){
        heading("控制中心", "不用打开应用，也能记下这一刻。");
        for(int i=1;i<=3;i++){
            final int slot=i;RecorderStore.Recorder r=store.bound(i);LinearLayout body=card();body.addView(text("快捷按钮 "+i,17,true));
            muted(body,r==null?"尚未绑定记录器":r.name());body.addView(button(this,r==null?"选择记录器并添加":"更换绑定",false,()->chooseTile(slot)));
        }
        content.addView(button(this,"如何添加到控制中心",false,this::tiles));
        heading("数据与备份", "数据保存在本机。换机或卸载前请导出备份。");
        LinearLayout data=card();data.addView(button(this,"导出备份 / 可读报告",false,this::pickExport));data.addView(button(this,"导入 JSON 备份",false,this::pickImport));
        muted(content,"瞬记 1.1 · Material Design 3\n无需账号，无网络权限。统计按手机当前时区计算。");
    }
    private void record(RecorderStore.Recorder r){
        if(r==null)return;
        RecorderStore.Entry e;
        try{e=store.record(r.id(),"app");}catch(RuntimeException error){message("记录未保存，请重试");android.util.Log.e("QuickRecorder","Saving record failed",error);return;}
        // Saving a click and editing its optional note are separate operations.
        render();RecorderTileService.refresh(this);root.performHapticFeedback(HapticFeedbackConstants.CONFIRM);
        Snackbar.make(root,"已记录 · "+r.name(),Snackbar.LENGTH_LONG).setAnchorView(navigation).setAction("添加备注",v->editNote(e,e.note())).show();
    }
    private void refresh(){render();RecorderTileService.refresh(this);}
    private void deleteEntry(RecorderStore.Entry e){
        new MaterialAlertDialogBuilder(this).setTitle("删除这次记录？").setMessage("删除后，相关统计会同步减少。").setNegativeButton("保留",null)
            .setPositiveButton("删除",(d,w)->{store.deleteEntry(e.id());refresh();message("记录已删除");}).show();
    }
    private BottomSheetDialog sheet(String title,String subtitle){
        if(editor!=null)editor.dismiss();editor=new BottomSheetDialog(this);
        LinearLayout form=column(editor.getContext());form.setPadding(dp(24),dp(16),dp(24),dp(24));
        TextView handle=text(editor.getContext(),"━",20,true);handle.setGravity(Gravity.CENTER);handle.setTextColor(getColor(R.color.muted));form.addView(handle);
        TextView heading=text(editor.getContext(),title,26,true);heading.setPadding(0,dp(12),0,dp(8));form.addView(heading);
        TextView caption=text(editor.getContext(),subtitle,13,false);caption.setTextColor(getColor(R.color.muted));caption.setPadding(0,0,0,dp(16));form.addView(caption);
        sheetForm=form;
        ScrollView scroller=new ScrollView(editor.getContext());scroller.setFillViewport(true);scroller.addView(form);editor.setContentView(scroller);
        editor.setOnDismissListener(d->{activeEntry=null;activeNote=null;});return editor;
    }
    private LinearLayout sheetForm;
    private TextInputEditText input(LinearLayout parent,String hint,String value,int limit,boolean multiline,int id){
        TextInputLayout layout=new TextInputLayout(parent.getContext(),null,com.google.android.material.R.attr.textInputStyle);
        layout.setHint(hint);layout.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        TextInputEditText edit=new TextInputEditText(layout.getContext());edit.setId(id);edit.setText(value);edit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(limit)});
        edit.setInputType(InputType.TYPE_CLASS_TEXT|(multiline?InputType.TYPE_TEXT_FLAG_MULTI_LINE:InputType.TYPE_TEXT_FLAG_CAP_SENTENCES));
        if(multiline){edit.setMinLines(3);edit.setMaxLines(6);edit.setGravity(Gravity.TOP|Gravity.START);}
        // TextInputLayout requires LinearLayout.LayoutParams. Generic ViewGroup params crash here.
        layout.addView(edit,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(8),0,dp(8));parent.addView(layout,lp);return edit;
    }
    private String value(TextInputEditText e){return e.getText()==null?"":e.getText().toString();}
    private void showSheet(BottomSheetDialog dialog){
        dialog.setOnShowListener(d->{
            android.widget.FrameLayout frame=dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if(frame!=null)com.google.android.material.bottomsheet.BottomSheetBehavior.from(frame).setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
        });dialog.show();
    }
    private void editRecorder(RecorderStore.Recorder r){
        BottomSheetDialog dialog=sheet(r==null?"新建记录器":"编辑记录器","把想留意的事情，变成一个按钮。");LinearLayout form=sheetForm;
        TextInputEditText name=input(form,"名称",r==null?"":r.name(),80,false,R.id.recorder_name);
        TextInputEditText purpose=input(form,"用途（选填）",r==null?"":r.purpose(),500,true,R.id.recorder_purpose);
        LinearLayout actions=row();actions.setGravity(Gravity.END);actions.addView(button(dialog.getContext(),"取消",false,dialog::dismiss));
        actions.addView(button(dialog.getContext(),"保存",true,()->{
            if(value(name).trim().isEmpty()){name.setError("请输入名称");return;}
            try{store.saveRecorder(r==null?null:r.id(),value(name),value(purpose));dialog.dismiss();refresh();}catch(RuntimeException e){name.setError("保存失败，请重试");}
        }));form.addView(actions);
        if(r!=null)form.addView(button(dialog.getContext(),"删除记录器",false,()->{
            dialog.dismiss();new MaterialAlertDialogBuilder(this).setTitle("删除“"+r.name()+"”？").setMessage("将删除该记录器及全部 "+store.stats(r.id()).total()+" 条记录，并解除控制中心绑定。")
                .setNegativeButton("取消",null).setPositiveButton("全部删除",(d,w)->{store.deleteRecorder(r.id());selected=null;refresh();}).show();
        }));showSheet(dialog);
    }
    private void editNote(RecorderStore.Entry e,String draft){
        if(isFinishing()||isDestroyed()||store.entry(e.id())==null)return;
        BottomSheetDialog dialog=sheet("补充备注",Instant.ofEpochMilli(e.time()).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("M月d日 HH:mm:ss"))+" · 时间已保存");
        LinearLayout form=sheetForm;activeEntry=e.id();activeNote=input(form,"写下这一刻…",draft,20000,true,R.id.entry_note);
        TextInputEditText note=activeNote;
        LinearLayout actions=row();actions.setGravity(Gravity.END);actions.addView(button(dialog.getContext(),"稍后再写",false,dialog::dismiss));
        actions.addView(button(dialog.getContext(),"保存备注",true,()->{
            try{store.note(e.id(),value(note));dialog.dismiss();render();message("备注已保存");}catch(RuntimeException error){note.setError("保存失败，请重试");}
        }));form.addView(actions);showSheet(dialog);
    }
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
