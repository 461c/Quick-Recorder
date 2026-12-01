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
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.util.TypedValue;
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
import java.util.Map;
import java.util.HashMap;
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
    private String lastRecordedId;
    private TextInputEditText activeName,activePurpose;
    private String activeRecorderId;
    private String editorKind;
    private Snackbar feedback;
    private final Map<String,Integer> pagePositions=new HashMap<>(),pageLimits=new HashMap<>();
    private List<RecorderStore.Recorder> displayedRecorders;
    private String renderedPage;
    private int renderGeneration;
    private boolean pendingPosition;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        WindowCompat.setDecorFitsSystemWindows(getWindow(),false);
        store=RecorderStore.get(this);
        if(state!=null){
            lastRecordedId=state.getString("lastRecordedId");selected=state.getString("selected");visible=state.getInt("visible",50);tab=state.getInt("tab",R.id.nav_recorders);
            Bundle positions=state.getBundle("pagePositions"),limits=state.getBundle("pageLimits");
            if(positions!=null)for(String key:positions.keySet())pagePositions.put(key,positions.getInt(key));
            if(limits!=null)for(String key:limits.keySet())pageLimits.put(key,limits.getInt(key));
        }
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
        navigation.setOnItemSelectedListener(item->{if(feedback!=null)feedback.dismiss();tab=item.getItemId();selected=null;render();return true;});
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
        if(state!=null&&"recorder".equals(state.getString("editorKind"))){
            String id=state.getString("recorderDraftId");RecorderStore.Recorder r=id==null?null:store.recorder(id);
            if(id==null||r!=null)root.post(()->editRecorder(r,state.getString("recorderDraftName",""),state.getString("recorderDraftPurpose","")));
        } else if(state!=null&&state.getString("entryDraftId")!=null){
            RecorderStore.Entry e=store.entry(state.getString("entryDraftId"));
            if(e!=null)root.post(()->editNote(e,state.getString("entryDraft",e.note())));
        }
    }
    @Override protected void onResume(){super.onResume();if(content!=null)render();}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);handleIntent(intent);}
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);out.putString("lastRecordedId",lastRecordedId);rememberPosition();out.putString("selected",selected);out.putInt("tab",tab);out.putInt("visible",visible);
        Bundle positions=new Bundle(),limits=new Bundle();
        for(var e:pagePositions.entrySet())positions.putInt(e.getKey(),e.getValue());
        for(var e:pageLimits.entrySet())limits.putInt(e.getKey(),e.getValue());
        out.putBundle("pagePositions",positions);out.putBundle("pageLimits",limits);out.putString("editorKind",editorKind);
        if(activeName!=null&&activePurpose!=null){out.putString("recorderDraftId",activeRecorderId);out.putString("recorderDraftName",value(activeName));out.putString("recorderDraftPurpose",value(activePurpose));}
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
        TextView t=text(title,20,true);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(24),0,dp(8));content.addView(t,lp);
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
    private void success(String value){if(!isFinishing()&&!isDestroyed())android.widget.Toast.makeText(this,value,android.widget.Toast.LENGTH_SHORT).show();}
    private void message(String value){if(!isFinishing()&&!isDestroyed())Snackbar.make(root,value,Snackbar.LENGTH_LONG).setAnchorView(navigation).show();}
    private void rememberPosition(){
        if(renderedPage!=null){
            if(!pendingPosition)pagePositions.put(renderedPage,scroll.getScrollY());
            pageLimits.put(renderedPage,visible);
        }
    }
    private void render(){
        rememberPosition();
        if(selected!=null&&store.recorder(selected)==null)selected=null;
        String nextPage=selected!=null?"recorder:"+selected:"tab:"+tab;
        visible=pageLimits.getOrDefault(nextPage,50);renderedPage=nextPage;
        int desiredY=pagePositions.getOrDefault(nextPage,0),generation=++renderGeneration;
        pendingPosition=true;
        content.removeAllViews();toolbar.getMenu().clear();toolbar.setNavigationIcon(null);
        displayedRecorders=store.recorders();
        boolean detail=selected!=null;
        toolbar.setTitle(detail?store.recorder(selected).name():tab==R.id.nav_timeline?"时间线":tab==R.id.nav_settings?"设置":"瞬记");
        if(detail){
            toolbar.setNavigationIcon(R.drawable.ic_back);toolbar.setNavigationContentDescription("返回");toolbar.setNavigationOnClickListener(v->{selected=null;render();});
        } else if(tab==R.id.nav_recorders){
            MenuItem create=toolbar.getMenu().add(0,R.id.create_recorder,0,"新建计数器");create.setIcon(R.drawable.ic_add);
            create.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS|MenuItem.SHOW_AS_ACTION_WITH_TEXT);create.setContentDescription("新建计数器");
            create.setOnMenuItemClickListener(item->{editRecorder(null);return true;});
        }
        boolean actionVisible=detail;
        mainAction.setVisibility(actionVisible?View.VISIBLE:View.GONE);
        content.setPadding(dp(20),dp(8),dp(20),dp(actionVisible?104:24));
        mainAction.setText(detail?"记录一次":"新建计数器");
        mainAction.setContentDescription(detail?"记录一次："+store.recorder(selected).name():"新建计数器");
        mainAction.setOnClickListener(v->{if(selected!=null){RecorderStore.Recorder recorder=store.recorder(selected);if(recorder!=null)record(recorder);}});
        if(detail)detail(store.recorder(selected));else if(tab==R.id.nav_timeline)timeline();else if(tab==R.id.nav_settings)settings();else home();
        scroll.post(()->{if(generation==renderGeneration){scroll.scrollTo(0,desiredY);pendingPosition=false;}});
    }
    private void summary(RecorderStore.Stats stats){
        LinearLayout body=card(color(com.google.android.material.R.attr.colorPrimaryContainer));
        LinearLayout line=row();line.setGravity(Gravity.CENTER_VERTICAL);
        long[] values={stats.today(),stats.week(),stats.total()};String[] labels={"今日","近 7 天","累计"};
        for(int i=0;i<3;i++){
            LinearLayout cell=column(this);cell.setGravity(Gravity.CENTER);
            TextView number=text(""+values[i],i==0?42:26,true);number.setGravity(Gravity.CENTER);number.setMaxLines(1);
            number.setTextColor(color(com.google.android.material.R.attr.colorOnPrimaryContainer));
            number.setAutoSizeTextTypeUniformWithConfiguration(16,i==0?42:26,1,TypedValue.COMPLEX_UNIT_SP);
            cell.addView(number,new LinearLayout.LayoutParams(-1,dp(56)));
            TextView label=text(labels[i],12,false);label.setGravity(Gravity.CENTER);label.setTextColor(number.getCurrentTextColor());
            label.setPadding(0,dp(4),0,0);cell.addView(label);
            line.addView(cell,new LinearLayout.LayoutParams(0,-2,1));
        }
        body.addView(line);
    }

    private void home(){
        muted(content,LocalDate.now().format(DateTimeFormatter.ofPattern("M月d日  EEEE",Locale.CHINA)));
        summary(store.stats(null));
        List<RecorderStore.Recorder> rs=displayedRecorders;Map<String,RecorderStore.Stats> counts=store.statsByRecorder();
        heading("计数器",rs.isEmpty()?null:rs.size()+" 个 · 点击卡片查看记录");
        if(rs.isEmpty()){
            LinearLayout empty=card();empty.addView(text("从一件小事开始",24,true));
            muted(empty,"喝水、散步、灵感……\n为想记录的事，创建一个按钮。");
        }
        RecorderStore.Entry last=lastRecordedId==null?null:store.entry(lastRecordedId);
        for(RecorderStore.Recorder r:rs){
            RecorderStore.Stats s=counts.get(r.id());LinearLayout body=card();body.setPadding(dp(20),dp(12),dp(20),dp(12));LinearLayout line=row();
            TextView avatar=text(r.name().substring(0,r.name().offsetByCodePoints(0,1)),20,true);avatar.setGravity(Gravity.CENTER);
            GradientDrawable circle=new GradientDrawable();circle.setShape(GradientDrawable.OVAL);circle.setColor(color(com.google.android.material.R.attr.colorSecondaryContainer));avatar.setBackground(circle);
            line.addView(avatar,new LinearLayout.LayoutParams(dp(44),dp(44)));
            LinearLayout words=column(this);words.setPadding(dp(14),0,dp(8),0);
            TextView name=text(r.name(),19,true);name.setMaxLines(2);name.setEllipsize(TextUtils.TruncateAt.END);words.addView(name);
            if(!r.purpose().isEmpty()){
                TextView caption=text(r.purpose(),12,false);caption.setTextColor(getColor(R.color.muted));caption.setMaxLines(1);caption.setEllipsize(TextUtils.TruncateAt.END);caption.setPadding(0,dp(5),0,0);words.addView(caption);
            }
            line.addView(words,new LinearLayout.LayoutParams(0,-2,1));
            MaterialButton plus=button(this,"",true,()->record(r));plus.setIconResource(R.drawable.ic_add);plus.setIconPadding(0);plus.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
            plus.setContentDescription("记录一次："+r.name());plus.setCornerRadius(dp(28));plus.setInsetTop(0);plus.setInsetBottom(0);plus.setPadding(dp(16),0,dp(16),0);
            line.addView(plus,new LinearLayout.LayoutParams(dp(56),dp(56)));body.addView(line);
            LinearLayout footer=row();footer.setMinimumHeight(dp(48));
            TextView count=text("今日 "+s.today()+" 次 · 累计 "+s.total()+" 次",12,false);count.setTextColor(getColor(R.color.muted));count.setMaxLines(1);count.setEllipsize(TextUtils.TruncateAt.END);footer.addView(count,new LinearLayout.LayoutParams(0,-2,1));
            if(last!=null&&last.recorderId().equals(r.id())){
                String label=last.note().isEmpty()?"添加备注":"编辑备注";
                MaterialButton note=button(this,getResources().getConfiguration().fontScale>1.3f?"":label,false,()->{RecorderStore.Entry current=store.entry(last.id());if(current!=null)editNote(current,current.note());});
                note.setContentDescription(label);note.setMinWidth(0);note.setMinimumWidth(0);
                if(getResources().getConfiguration().fontScale>1.3f){note.setIconResource(R.drawable.ic_edit);note.setIconPadding(0);note.setPadding(dp(12),0,dp(12),0);}
                footer.addView(note,new LinearLayout.LayoutParams(-2,dp(48)));
            }
            body.addView(footer,new LinearLayout.LayoutParams(-1,dp(48)));
            plus.setStateDescription("今日 "+s.today()+" 次");
            MaterialCardView card=(MaterialCardView)body.getParent();card.setContentDescription("查看记录："+r.name());card.setStateDescription("今日 "+s.today()+" 次，累计 "+s.total()+" 次");card.setClickable(true);card.setFocusable(true);
            card.setOnClickListener(v->{selected=r.id();render();});
        }
    }
    private void detail(RecorderStore.Recorder r){
        if(!r.purpose().isEmpty())muted(content,r.purpose());
        summary(store.stats(r.id()));
        LinearLayout actions=row();actions.setGravity(Gravity.CENTER_VERTICAL);actions.setPadding(0,dp(8),0,dp(4));
        MaterialButton edit=button(this,"快速修改",true,()->editRecorder(r));
        MaterialButton delete=button(this,"删除计数器",false,()->confirmDeleteRecorder(r));
        edit.setContentDescription("快速修改");delete.setContentDescription("删除计数器");
        int error=color(androidx.appcompat.R.attr.colorError);
        delete.setTextColor(error);delete.setIconResource(R.drawable.ic_delete);delete.setIconTint(ColorStateList.valueOf(error));
        delete.setStrokeColor(ColorStateList.valueOf(error));delete.setStrokeWidth(dp(1));delete.setIconPadding(dp(6));
        actions.addView(edit,new LinearLayout.LayoutParams(0,dp(52),1));
        LinearLayout.LayoutParams deleteLp=new LinearLayout.LayoutParams(0,dp(52),1);deleteLp.setMargins(dp(8),0,0,0);actions.addView(delete,deleteLp);
        content.addView(actions);
        heading("记录", "点击记录可补充备注");
        entries(store.entries(r.id(),visible+1,0),false);
    }
    private void timeline(){
        heading("最近记录", "共 "+store.stats(null).total()+" 次 · "+ZoneId.systemDefault().getId());entries(store.timeline(visible+1),true);
    }
    private String dayLabel(LocalDate date){
        LocalDate today=LocalDate.now();
        if(date.equals(today))return "今天";
        if(date.equals(today.minusDays(1)))return "昨天";
        return date.format(DateTimeFormatter.ofPattern(date.getYear()==today.getYear()?"M月d日 EEEE":"uuuu年M月d日",Locale.CHINA));
    }
    private void entries(List<RecorderStore.Entry> es,boolean showName){
        if(es.isEmpty()){LinearLayout body=card();body.addView(text("还没有记录",20,true));muted(body,"点击记录按钮，就会自动保存时间。");return;}
        Map<String,String> names=new HashMap<>();for(var r:displayedRecorders)names.put(r.id(),r.name());
        String previous="";
        for(int i=0;i<Math.min(es.size(),visible);i++){
            RecorderStore.Entry e=es.get(i);var time=Instant.ofEpochMilli(e.time()).atZone(ZoneId.systemDefault());
            String day=time.toLocalDate().toString();if(!day.equals(previous)){muted(content,dayLabel(time.toLocalDate()));previous=day;}
            LinearLayout body=card();body.setPadding(dp(16),dp(8),dp(12),dp(12));
            MaterialCardView container=(MaterialCardView)body.getParent();container.setRadius(dp(20));
            LinearLayout line=row();LinearLayout title=column(this);
            if(showName){TextView name=text(names.getOrDefault(e.recorderId(),"记录"),15,true);name.setMaxLines(1);name.setEllipsize(TextUtils.TruncateAt.END);title.addView(name);}
            TextView metadata=text(time.format(DateTimeFormatter.ofPattern("HH:mm:ss"))+" · "+(e.source().equals("tile")?"控制中心":"应用"),12,false);
            metadata.setTextColor(getColor(R.color.muted));metadata.setPadding(0,showName?dp(4):0,0,0);title.addView(metadata);
            line.addView(title,new LinearLayout.LayoutParams(0,-2,1));
            MaterialButton more=button(this,"",false,()->{});more.setIconResource(R.drawable.ic_more);more.setIconPadding(0);more.setPadding(dp(12),0,dp(12),0);more.setMinWidth(0);more.setMinimumWidth(0);
            more.setTag("entry-menu:"+e.id());more.setContentDescription("记录操作，"+time.format(DateTimeFormatter.ofPattern("M月d日 HH:mm:ss")));
            more.setOnClickListener(v->{PopupMenu menu=new PopupMenu(this,more);menu.getMenu().add("编辑备注").setOnMenuItemClickListener(x->{editNote(e,e.note());return true;});
                menu.getMenu().add("删除记录").setOnMenuItemClickListener(x->{deleteEntry(e);return true;});menu.show();});
            line.addView(more,new LinearLayout.LayoutParams(dp(48),dp(48)));body.addView(line);
            TextView note=text(e.note().isEmpty()?"添加备注":e.note(),15,false);note.setTextColor(e.note().isEmpty()?color(androidx.appcompat.R.attr.colorPrimary):getColor(R.color.ink));
            note.setMaxLines(4);note.setEllipsize(TextUtils.TruncateAt.END);note.setPadding(0,dp(2),dp(4),dp(4));body.addView(note);
            container.setTag("entry:"+e.id());container.setContentDescription("编辑备注，"+names.getOrDefault(e.recorderId(),"记录")+"，"+time.format(DateTimeFormatter.ofPattern("HH:mm:ss"))+"，"+(e.note().isEmpty()?"添加备注":e.note().substring(0,Math.min(120,e.note().length()))));
            container.setOnClickListener(v->editNote(e,e.note()));container.setClickable(true);container.setFocusable(true);
        }
        if(es.size()>visible)content.addView(button(this,"加载更多",false,()->{visible+=50;render();}));
    }

    private void settings(){
        heading("控制中心", "绑定记录器，下拉控制中心即可记录。");
        LinearLayout shortcuts=card();shortcuts.setPadding(dp(16),dp(4),dp(16),dp(4));
        for(int i=1;i<=3;i++){
            final int slot=i;RecorderStore.Recorder r=store.bound(i);
            settingRow(shortcuts,"快捷按钮 "+i,r==null?"未绑定":r.name(),()->chooseTile(slot),i<3);
        }
        content.addView(button(this,"添加按钮的操作说明",false,this::tiles));
        heading("数据与备份", "换机或卸载前，请先导出 JSON 备份。");
        LinearLayout data=card();data.setPadding(dp(16),dp(4),dp(16),dp(4));
        settingRow(data,"导出数据","JSON 备份 / Markdown 报告",this::pickExport,true);
        settingRow(data,"导入备份","从 JSON 文件合并恢复",this::pickImport,false);
        muted(content,"瞬记 1.1.3 · 本地保存，无需账号\n按手机当前时区统计，不联网收集记录。");
    }
    private void settingRow(LinearLayout parent,String title,String subtitle,Runnable action,boolean divider){
        LinearLayout line=row();line.setPadding(0,dp(14),0,dp(14));line.setMinimumHeight(dp(72));
        LinearLayout labels=column(this);labels.addView(text(title,16,true));TextView secondary=text(subtitle,13,false);secondary.setTextColor(getColor(R.color.muted));secondary.setPadding(0,dp(5),dp(8),0);secondary.setMaxLines(2);secondary.setEllipsize(TextUtils.TruncateAt.END);labels.addView(secondary);
        line.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        android.widget.ImageView arrow=new android.widget.ImageView(this);arrow.setImageResource(R.drawable.ic_chevron);arrow.setImageTintList(ColorStateList.valueOf(getColor(R.color.muted)));line.addView(arrow,new LinearLayout.LayoutParams(dp(20),dp(20)));
        TypedValue background=new TypedValue();getTheme().resolveAttribute(android.R.attr.selectableItemBackground,background,true);line.setBackgroundResource(background.resourceId);
        line.setContentDescription(title+"，"+subtitle);line.setFocusable(true);line.setClickable(true);line.setOnClickListener(v->action.run());parent.addView(line,new LinearLayout.LayoutParams(-1,-2));
        if(divider){View rule=new View(this);rule.setBackgroundColor(getColor(R.color.muted));rule.setAlpha(.12f);parent.addView(rule,new LinearLayout.LayoutParams(-1,dp(1)));}
    }

    private void record(RecorderStore.Recorder r){
        if(r==null)return;
        RecorderStore.Entry e;
        try{e=store.record(r.id(),"app");}catch(RuntimeException error){message("记录未保存，请重试");android.util.Log.e("QuickRecorder","Saving record failed",error);return;}
        // Saving a click and editing its optional note are separate operations.
        lastRecordedId=e.id();
        render();RecorderTileService.refresh(this);root.performHapticFeedback(HapticFeedbackConstants.CONFIRM);
        if(selected!=null)success("已记录，可点击记录补充备注");
    }
    private void refresh(){render();RecorderTileService.refresh(this);}
    private void deleteEntry(RecorderStore.Entry e){
        new MaterialAlertDialogBuilder(this).setTitle("删除这次记录？").setMessage("删除后，相关统计会同步减少。").setNegativeButton("保留",null)
            .setPositiveButton("删除",(d,w)->{store.deleteEntry(e.id());refresh();success("记录已删除");}).show();
    }
    private BottomSheetDialog sheet(String title,String subtitle){
        if(editor!=null)editor.dismiss();editor=new BottomSheetDialog(this);
        LinearLayout form=column(editor.getContext());form.setPadding(dp(24),dp(16),dp(24),dp(24));
        View handle=new View(editor.getContext());GradientDrawable shape=new GradientDrawable();shape.setCornerRadius(dp(2));shape.setColor(getColor(R.color.muted));handle.setBackground(shape);handle.setAlpha(.4f);
        LinearLayout.LayoutParams handleParams=new LinearLayout.LayoutParams(dp(32),dp(4));handleParams.gravity=Gravity.CENTER_HORIZONTAL;handleParams.bottomMargin=dp(12);form.addView(handle,handleParams);
        TextView heading=text(editor.getContext(),title,24,true);heading.setPadding(0,dp(12),0,dp(8));form.addView(heading);
        TextView caption=text(editor.getContext(),subtitle,13,false);caption.setTextColor(getColor(R.color.muted));caption.setPadding(0,0,0,dp(16));form.addView(caption);
        sheetForm=form;
        ScrollView scroller=new ScrollView(editor.getContext());scroller.setFillViewport(true);scroller.addView(form);editor.setContentView(scroller);
        editor.setOnDismissListener(d->{activeEntry=null;activeNote=null;activeName=null;activePurpose=null;activeRecorderId=null;editorKind=null;});return editor;
    }
    private LinearLayout sheetForm;
    private TextInputEditText input(LinearLayout parent,String hint,String value,int limit,boolean multiline,int id){
        TextInputLayout layout=new TextInputLayout(parent.getContext(),null,com.google.android.material.R.attr.textInputStyle);
        layout.setHint(hint);layout.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        TextInputEditText edit=new TextInputEditText(layout.getContext());edit.setId(id);edit.setText(value);edit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(limit)});
        edit.setInputType(InputType.TYPE_CLASS_TEXT|(multiline?InputType.TYPE_TEXT_FLAG_MULTI_LINE:InputType.TYPE_TEXT_FLAG_CAP_SENTENCES));
        if(multiline){edit.setMinLines(id==R.id.recorder_purpose?2:3);edit.setMaxLines(id==R.id.recorder_purpose?4:7);edit.setGravity(Gravity.TOP|Gravity.START);}
        else {edit.setSingleLine(true);edit.setImeOptions(EditorInfo.IME_ACTION_NEXT);}
        // TextInputLayout requires LinearLayout.LayoutParams. Generic ViewGroup params crash here.
        layout.addView(edit,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(8),0,dp(8));parent.addView(layout,lp);return edit;
    }
    private String value(TextInputEditText e){return e.getText()==null?"":e.getText().toString();}
    private void showSheet(BottomSheetDialog dialog){
        dialog.setOnShowListener(d->{
            android.widget.FrameLayout frame=dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if(frame!=null){var behavior=com.google.android.material.bottomsheet.BottomSheetBehavior.from(frame);behavior.setMaxWidth(dp(640));behavior.setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);}
            if(dialog.getWindow()!=null)dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        });dialog.show();
    }
    private void editRecorder(RecorderStore.Recorder r){editRecorder(r,r==null?"":r.name(),r==null?"":r.purpose());}
    private void editRecorder(RecorderStore.Recorder r,String draftName,String draftPurpose){
        BottomSheetDialog dialog=sheet(r==null?"新建计数器":"编辑计数器","把想留意的事情，变成一个按钮。");LinearLayout form=sheetForm;
        TextInputEditText name=input(form,"名称",draftName,80,false,R.id.recorder_name);
        TextInputEditText purpose=input(form,"用途（选填）",draftPurpose,500,true,R.id.recorder_purpose);
        editorKind="recorder";activeName=name;activePurpose=purpose;activeRecorderId=r==null?null:r.id();
        LinearLayout actions=row();actions.setGravity(Gravity.END);actions.addView(button(dialog.getContext(),"取消",false,dialog::dismiss));
        actions.addView(button(dialog.getContext(),"保存",true,()->{
            if(value(name).trim().isEmpty()){name.setError("请输入名称");return;}
            try{store.saveRecorder(r==null?null:r.id(),value(name),value(purpose));dialog.dismiss();refresh();}catch(RuntimeException e){name.setError("保存失败，请重试");}
        }));form.addView(actions);
        if(r!=null)form.addView(button(dialog.getContext(),"删除计数器",false,()->{
            dialog.dismiss();confirmDeleteRecorder(r);
        }));showSheet(dialog);
    }
    private void confirmDeleteRecorder(RecorderStore.Recorder recorder){
        if(recorder==null)return;
        new MaterialAlertDialogBuilder(this).setTitle("删除“"+recorder.name()+"”？")
            .setMessage("将删除该计数器及全部 "+store.stats(recorder.id()).total()+" 条记录，并解除控制中心绑定。")
            .setNegativeButton("取消",null).setPositiveButton("全部删除",(dialog,which)->{
                store.deleteRecorder(recorder.id());selected=null;refresh();success("计数器已删除");
            }).show();
    }
    private void editNote(RecorderStore.Entry e,String draft){
        if(isFinishing()||isDestroyed()||store.entry(e.id())==null)return;
        BottomSheetDialog dialog=sheet("补充备注",Instant.ofEpochMilli(e.time()).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("uuuu年M月d日 HH:mm:ss"))+" · 时间已保存");
        LinearLayout form=sheetForm;editorKind="note";activeEntry=e.id();activeNote=input(form,"写下这一刻…",draft,20000,true,R.id.entry_note);
        TextInputEditText note=activeNote;
        LinearLayout actions=row();actions.setGravity(Gravity.END);actions.addView(button(dialog.getContext(),"稍后再写",false,dialog::dismiss));
        actions.addView(button(dialog.getContext(),"保存备注",true,()->{
            try{store.note(e.id(),value(note));dialog.dismiss();render();success("备注已保存");}catch(RuntimeException error){note.setError("保存失败，请重试");}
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
        RecorderStore.Recorder current=store.bound(slot);int checked=rs.size();
        for(int i=0;i<rs.size();i++)if(current!=null&&rs.get(i).id().equals(current.id()))checked=i;
        new MaterialAlertDialogBuilder(this).setTitle("按钮 "+slot+" 记录什么？").setSingleChoiceItems(labels,checked,(d,w)->{
            d.dismiss();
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
                    runOnUiThread(()->{transferring=false;success("已导出到所选文件");});
                }
            }catch(Exception e){runOnUiThread(()->{transferring=false;message((request==IMPORT?"导入失败，数据未更改：":"导出失败，请重试：")+e.getMessage());});}
        });
    }
    private void merge(JSONObject backup){
        transferring=true;IO.execute(()->{try{int[] count=store.importBackup(backup);runOnUiThread(()->{transferring=false;if(!isDestroyed()){refresh();success("导入完成：新增 "+count[0]+" 个记录器、"+count[1]+" 条记录");}});}
            catch(Exception e){runOnUiThread(()->{transferring=false;message("导入失败，已回滚："+e.getMessage());});}});
    }
}
