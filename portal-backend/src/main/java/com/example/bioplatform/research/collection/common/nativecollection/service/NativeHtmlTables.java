package com.example.bioplatform.research.collection.common.nativecollection.service;

import org.springframework.web.util.HtmlUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** 只解析指定业务表的行与单元格，不在整个页面中扫描PMID或跟随任意链接。 */
public final class NativeHtmlTables {
    private NativeHtmlTables() { }
    /** 按实际table id定位，避免把页头、统计图和页脚的其他文献混进结果。 */
    public static String table(String html, String id) {
        var start = Pattern.compile("(?is)<table\\b[^>]*\\bid\\s*=\\s*['\"]" + Pattern.quote(id) + "['\"][^>]*>").matcher(html);
        if (!start.find()) throw new IllegalStateException("页面缺少业务表：" + id);
        int end = html.toLowerCase(Locale.ROOT).indexOf("</table>", start.end());
        if (end < 0) throw new IllegalStateException("业务表不完整：" + id);
        return html.substring(start.end(), end);
    }
    /** 表体按原顺序返回；表头不作为资源数据。 */
    public static List<List<String>> rows(String html) {
        var result = new ArrayList<List<String>>();
        var row = Pattern.compile("(?is)<tr\\b[^>]*>(.*?)</tr>").matcher(html);
        while (row.find()) {
            var cells = new ArrayList<String>();
            var cell = Pattern.compile("(?is)<td\\b[^>]*>(.*?)</td>").matcher(row.group(1));
            while (cell.find()) cells.add(cell.group(1));
            if (!cells.isEmpty()) result.add(cells);
        }
        return result;
    }
    /** 标准HTML实体解码后统一空白；不进行模糊匹配或网络搜索。 */
    public static String plain(String value) {
        return HtmlUtils.htmlUnescape(value.replaceAll("(?is)<[^>]+>", " ")).replace('\u00a0', ' ').replaceAll("\\s+", " ").trim();
    }
    /** 在当前字段中提取明确编号，保留顺序并去重。 */
    public static List<String> ids(String field, String expression) {
        var ids = new java.util.LinkedHashSet<String>(); var matcher = Pattern.compile(expression).matcher(field);
        while (matcher.find()) ids.add(matcher.group());
        return List.copyOf(ids);
    }
}
