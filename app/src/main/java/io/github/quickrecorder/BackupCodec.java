package io.github.quickrecorder;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class BackupCodec {
    private BackupCodec() {}
    public static void validate(JSONObject root) throws JSONException {
        if(!"quick-recorder".equals(root.getString("format")) || !(root.get("version") instanceof Integer) || root.getInt("version")!=1)
            throw new IllegalArgumentException("不支持的备份格式或版本");
        JSONArray rs=root.getJSONArray("recorders"), es=root.getJSONArray("entries");
        if(rs.length()>1000 || es.length()>50000)throw new IllegalArgumentException("每次导入最多 1000 个记录器和 50000 条记录");
        Set<String> recorders=new HashSet<>(),entries=new HashSet<>();
        for(int i=0;i<rs.length();i++) {
            JSONObject r=rs.getJSONObject(i);String id=uuid(r,"id");
            if(!recorders.add(id))throw new IllegalArgumentException("备份存在重复记录器 ID");
            String name=string(r,"name",80);
            if(name.trim().isEmpty())throw new IllegalArgumentException("记录器名称不能为空");
            string(r,"purpose",500);
        }
        for(int i=0;i<es.length();i++) {
            JSONObject e=es.getJSONObject(i);String id=uuid(e,"id");
            if(!entries.add(id))throw new IllegalArgumentException("备份存在重复记录 ID");
            if(!recorders.contains(uuid(e,"recorderId")))throw new IllegalArgumentException("记录引用了不存在的记录器");
            long time=Instant.parse(string(e,"occurredAt",64)).toEpochMilli();
            if(time<0 || time>253402300799999L)throw new IllegalArgumentException("记录时间超出范围");
            string(e,"note",20000);String source=string(e,"source",10);
            if(!source.equals("app") && !source.equals("tile"))throw new IllegalArgumentException("不支持的记录来源");
        }
    }
    private static String string(JSONObject o,String key,int max) throws JSONException {
        Object value=o.get(key);
        if(!(value instanceof String s) || s.length()>max)throw new IllegalArgumentException("无效字段："+key);
        return (String)value;
    }
    private static String uuid(JSONObject o,String key) throws JSONException {
        String id=string(o,key,36);
        if(!UUID.fromString(id).toString().equals(id))throw new IllegalArgumentException("无效 ID");
        return id;
    }
    public static String markdown(JSONObject root) throws JSONException {
        StringBuilder out=new StringBuilder("# 瞬记 · 记录报告\n\n导出时间：").append(root.getString("exportedAt")).append("\n\n显示时区：").append(root.getString("timezone")).append("\n\n");
        DateTimeFormatter fmt=DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss XXX").withZone(ZoneId.of(root.getString("timezone")));
        JSONArray rs=root.getJSONArray("recorders"),es=root.getJSONArray("entries");
        for(int i=0;i<rs.length();i++) {
            JSONObject r=rs.getJSONObject(i);int count=0;
            StringBuilder rows=new StringBuilder();
            for(int j=es.length()-1;j>=0;j--) {
                JSONObject e=es.getJSONObject(j);
                if(!e.getString("recorderId").equals(r.getString("id")))continue;
                count++;rows.append("| ").append(fmt.format(Instant.parse(e.getString("occurredAt")))).append(" | ").append(e.getString("source").equals("tile")?"控制中心":"应用").append(" | ").append(escape(e.getString("note"))).append(" |\n");
            }
            out.append("## ").append(escape(r.getString("name"))).append("\n\n用途：").append(escape(r.getString("purpose"))).append("\n\n总计：").append(count).append(" 次\n\n| 时间 | 来源 | 备注 |\n| --- | --- | --- |\n").append(rows).append("\n");
        }
        return out.append("---\nMarkdown 供阅读；恢复数据请使用 JSON 备份。\n").toString();
    }
    private static String escape(String s) {
        // Encode original characters once; never re-escape generated numeric entities.
        String normalized=s.replace("\r\n","\n").replace("\r","\n");
        StringBuilder out=new StringBuilder();
        for(int i=0;i<normalized.length();i++) {
            char c=normalized.charAt(i);
            switch(c) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '\n' -> out.append("<br>");
                case '\\','|','*','_','`','#','[',']' -> out.append("&#").append((int)c).append(';');
                default -> out.append(c);
            }
        }
        return out.toString();
    }
}
