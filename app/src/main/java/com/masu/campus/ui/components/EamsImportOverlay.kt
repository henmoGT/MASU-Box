package com.masu.campus.ui.components

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.masu.campus.ScheduleItem
import com.masu.campus.ui.theme.AppPalette
import org.json.JSONObject

data class EamsExtractResult(
    val detectedWeek: Int?,
    val courses: List<ScheduleItem>
)

private const val EAMS_HOME_URL = "https://jwxt.masu.edu.cn/eams/home.action"
private const val EAMS_BRIDGE_NAME = "MasuEamsBridge"
private const val DESKTOP_CHROME_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

/**
 * 若马院教务 home.action 因 WebView 环境未自动执行外部静态资源（表现为 jQuery / bg 未定义且无样式），
 * 自动通过同源 fetch 拉取 CSS 与核心脚本并按序注入，立即恢复完整蓝底顶栏、左侧菜单与课表交互。
 */
private val EAMS_SELF_REPAIR_JS = """
(function() {
  if (window.__masuEamsRepaired || (typeof window.jQuery !== 'undefined' && typeof window.bg !== 'undefined')) return;
  window.__masuEamsRepaired = true;

  var cssUrls = [
    '/eams/static/themes/default/beangle-ui,colorbox,chosen.css',
    '/eams/static/css/foundation.css',
    '/eams/static/themes/default/home.css?v2'
  ];
  var headEl = document.head || document.documentElement;
  var firstInlineStyle = headEl.querySelector('style');
  cssUrls.forEach(function(u) {
    // 预先按原始顺序插入占位 <style>，且放在页面自带内联 <style> 之前，避免 foundation.css 覆盖 home.css 与顶栏样式
    var st = document.createElement('style');
    st.type = 'text/css';
    if (firstInlineStyle && firstInlineStyle.parentNode === headEl) {
      headEl.insertBefore(st, firstInlineStyle);
    } else {
      headEl.appendChild(st);
    }
    var baseDir = u.slice(0, u.lastIndexOf('/') + 1);
    fetch(u, { credentials: 'include' })
      .then(function(r) { return r.ok ? r.text() : ''; })
      .then(function(css) {
        if (!css) return;
        st.textContent = css.replace(/url\(\s*(['"]?)(?!data:|https?:|\/)([^)'"]+)\1\s*\)/gi, 'url($1' + baseDir + '$2$1)');
      })
      .catch(function() {});
  });

  // 兜底修正顶栏 .banner 高度与白色标题定位，确保蓝底横幅与左侧菜单完整显示
  var fixSt = document.createElement('style');
  fixSt.type = 'text/css';
  fixSt.textContent =
    '.banner{min-height:68px !important;height:auto !important;background-color:#0b5aa6 !important;background-size:cover !important;position:relative !important;padding-bottom:4px !important;}' +
    '.banner .logo_and_name{color:#fff !important;}' +
    '.banner .logo_and_name .system{position:absolute !important;top:18px !important;left:155px !important;color:#fff !important;margin:0 !important;}' +
    '.banner .logo_and_name .time{position:absolute !important;top:22px !important;left:400px !important;color:#fff !important;margin:0 !important;}' +
    '.banner .banner_area{float:right !important;margin:6px 8px 0 0 !important;color:#fff !important;line-height:24px !important;}' +
    '.banner .banner_area form{margin:0 !important;display:inline-flex !important;align-items:center !important;gap:4px !important;}' +
    '.banner .banner_area a,.banner .banner_area span{color:#fff !important;}';
  headEl.appendChild(fixSt);

  var jsUrls = [
    '/eams/static/scripts/jquery/jquery,jquery.ui.core.js?bg=3.4.4',
    '/eams/static/scripts/plugins/jquery-form,jquery-history,jquery-colorbox,jquery-chosen.js?bg=3.4.4',
    '/eams/static/js/plugins/jquery.subscribe,/js/struts2/jquery.struts2,jquery.ui.struts2.js?bg=3.4.4',
    '/eams/static/scripts/beangle/beangle,beangle-ui.js?bg=3.4.4',
    '/eams/static/scripts/underscore.min.js',
    '/eams/static/scripts/course/TaskActivity.js?v3.21'
  ];

  function loadSeq(idx) {
    if (idx >= jsUrls.length) {
      try {
        window.App = { contextPath: '/eams' };
        if (window.jQuery) {
          if (jQuery.struts2_jquery) jQuery.struts2_jquery.version = '3.6.1';
          jQuery.scriptPath = '/eams/static/';
          jQuery.struts2_jquerySuffix = '';
          jQuery.ajaxSettings.traditional = true;
          jQuery.ajaxSetup({ cache: false });
        }
        if (window.beangle) beangle.contextPath = '/eams';
        if (window.bg && typeof bg.Go === 'function') {
          if (document.getElementById('menu_panel')) {
            bg.Go('/eams/home!submenus.action?menu.id=', 'menu_panel', 'false');
          }
          if (document.getElementById('main')) {
            bg.Go('/eams/home!welcome.action', 'main', 'false');
          }
        }
      } catch (e) {}
      return;
    }
    fetch(jsUrls[idx], { credentials: 'include' })
      .then(function(r) { return r.ok ? r.text() : ''; })
      .then(function(code) {
        if (code) {
          try { (0, eval)(code); } catch (e) {}
        }
        loadSeq(idx + 1);
      })
      .catch(function() { loadSeq(idx + 1); });
  }
  loadSeq(0);
})();
""".trimIndent()

/**
 * 针对马鞍山学院树维 EAMS 教务系统的三引擎课表提取脚本：
 * 1) 优先读取当前页原生 table0.activities（支持马院 1D 扁平 77 格与 2D，零网络请求）；
 * 2) 其次解析当前页 DOM 课表表格（支持 rowSpan 跨大节与括号嵌套教室）；
 * 3) 若当前停在教务首页尚未点开课表，则自动携带登录态 Cookie 请求
 *    /eams/courseTableForStd.action 与 /eams/courseTableForStd!courseTable.action
 *    （内置一次瞬时网络失败重试），直接解析本学期完整课表与当前教学周。
 */
private val EAMS_ASYNC_EXTRACT_JS = """
(function() {
  function reportResult(payload) {
    try {
      if (window.MasuEamsBridge && typeof window.MasuEamsBridge.onResult === 'function') {
        window.MasuEamsBridge.onResult(JSON.stringify(payload));
      }
    } catch (e) {}
  }

  function slotFromUnit(u) {
    if (u <= 1) return 0;
    if (u <= 3) return 1;
    if (u <= 5) return 2;
    if (u <= 7) return 3;
    return 4;
  }
  function defaultTimeForSlot(s) {
    var map = ['08:20 - 09:55', '10:15 - 11:50', '13:50 - 15:25', '15:45 - 17:20', '18:20 - 20:45'];
    return map[s] || map[0];
  }
  function stripCourseCode(name) {
    if (!name) return '';
    return name.replace(/\(\d{6,}[\d.]*\)\s*$/g, '').trim();
  }
  function parseValidWeeksBitmap(bits) {
    if (!bits || typeof bits !== 'string') return { start: 1, end: 20, type: 0, note: '' };
    var weeks = [];
    for (var i = 1; i < bits.length; i++) {
      if (bits.charAt(i) === '1') weeks.push(i);
    }
    if (weeks.length === 0) return { start: 1, end: 20, type: 0, note: '' };
    var start = weeks[0];
    var end = weeks[weeks.length - 1];
    var allOdd = weeks.every(function(w) { return w % 2 === 1; });
    var allEven = weeks.every(function(w) { return w % 2 === 0; });
    var type = 0;
    if (weeks.length > 1 && allOdd) type = 1;
    else if (weeks.length > 1 && allEven) type = 2;
    var note = '';
    var expectedStep = type === 0 ? 1 : 2;
    var discontinuous = false;
    for (var k = 1; k < weeks.length; k++) {
      if (weeks[k] - weeks[k - 1] !== expectedStep) { discontinuous = true; break; }
    }
    if (discontinuous) {
      note = '上课周次:' + weeks.join(',');
    }
    return { start: start, end: end, type: type, note: note };
  }
  function parseWeekText(weekStr) {
    var clean = (weekStr || '').trim();
    var type = 0;
    if (clean.indexOf('单') >= 0) type = 1;
    else if (clean.indexOf('双') >= 0) type = 2;
    var nums = clean.match(/\d+/g);
    if (!nums || nums.length === 0) return { start: 1, end: 20, type: type, note: '' };
    var ints = nums.map(function(n) { return parseInt(n, 10); }).filter(function(n) { return n >= 1 && n <= 25; });
    if (ints.length === 0) return { start: 1, end: 20, type: type, note: '' };
    var start = Math.min.apply(null, ints);
    var end = Math.max.apply(null, ints);
    var note = clean.indexOf('、') >= 0 ? ('周次:' + clean) : '';
    return { start: start, end: end, type: type, note: note };
  }
  function readBalancedGroup(str, startIdx) {
    if (startIdx >= str.length || str.charAt(startIdx) !== '(') return null;
    var depth = 0;
    for (var i = startIdx; i < str.length; i++) {
      var ch = str.charAt(i);
      if (ch === '(') depth++;
      else if (ch === ')') {
        depth--;
        if (depth === 0) return { content: str.slice(startIdx + 1, i), endIdx: i };
      }
    }
    return null;
  }
  function parseCellText(rawText, dayOfWeek, slotIndex) {
    var text = (rawText || '').replace(/\s+/g, ' ').trim();
    if (!text) return [];
    var items = [];
    var codeRegex = /\(\d{6,}[\d.]*\)/g;
    var matches = [];
    var m;
    while ((m = codeRegex.exec(text)) !== null) {
      matches.push({ index: m.index, end: m.index + m[0].length });
    }
    if (matches.length > 0) {
      var prevEnd = 0;
      for (var i = 0; i < matches.length; i++) {
        var title = text.slice(prevEnd, matches[i].index).trim();
        var pos = matches[i].end;
        while (pos < text.length && text.charAt(pos) === ' ') pos++;
        var teacher = '';
        var g1 = readBalancedGroup(text, pos);
        if (g1) {
          teacher = g1.content.trim();
          pos = g1.endIdx + 1;
          while (pos < text.length && text.charAt(pos) === ' ') pos++;
        }
        var weekInfo = { start: 1, end: 20, type: 0, note: '' };
        var location = '校内';
        var g2 = readBalancedGroup(text, pos);
        if (g2) {
          var inner = g2.content.trim();
          var commaIdx = inner.indexOf(',');
          if (commaIdx === -1) commaIdx = inner.indexOf('，');
          if (commaIdx >= 0) {
            weekInfo = parseWeekText(inner.slice(0, commaIdx));
            location = inner.slice(commaIdx + 1).trim() || '校内';
          } else {
            weekInfo = parseWeekText(inner);
          }
          pos = g2.endIdx + 1;
        }
        prevEnd = pos;
        if (title) {
          items.push({
            title: title,
            teacher: teacher,
            location: location,
            dayOfWeek: dayOfWeek,
            sectionSlot: slotIndex,
            time: defaultTimeForSlot(slotIndex),
            startWeek: weekInfo.start,
            endWeek: weekInfo.end,
            weekType: weekInfo.type,
            remark: weekInfo.note
          });
        }
      }
    }
    return items;
  }

  function detectWeekFromText(text) {
    if (!text) return null;
    var m = text.match(/(\d{1,2})\s*周\s*星期/);
    if (m) return parseInt(m[1], 10);
    return null;
  }

  function detectCurrentWeek(docs) {
    for (var i = 0; i < docs.length; i++) {
      try {
        var bodyText = docs[i].body ? docs[i].body.innerText : '';
        var w = detectWeekFromText(bodyText);
        if (w) return w;
      } catch (e) {}
    }
    return null;
  }

  function createCollector() {
    var results = [];
    var seenMap = {};
    function addUnique(c) {
      var key = [c.dayOfWeek, c.sectionSlot, c.title, c.location, c.weekType].join('|');
      var existing = seenMap[key];
      if (!existing) {
        seenMap[key] = c;
        results.push(c);
      } else {
        if (c.startWeek < existing.startWeek) existing.startWeek = c.startWeek;
        if (c.endWeek > existing.endWeek) existing.endWeek = c.endWeek;
        if (!existing.teacher && c.teacher) existing.teacher = c.teacher;
        if (c.remark && (!existing.remark || c.remark.length > existing.remark.length)) {
          existing.remark = c.remark;
        }
      }
    }
    function collectActivity(act, dayIndex, unitIndex) {
      if (!act) return;
      var title = stripCourseCode(act.courseName || act.taskName || '');
      if (!title) return;
      var slot = slotFromUnit(unitIndex);
      var wk = parseValidWeeksBitmap(act.vaildWeeks || act.validWeeks || '');
      addUnique({
        title: title,
        teacher: (act.teacherName || '').trim(),
        location: (act.roomName || '').trim() || '校内',
        dayOfWeek: dayIndex + 1,
        sectionSlot: slot,
        time: defaultTimeForSlot(slot),
        startWeek: wk.start,
        endWeek: wk.end,
        weekType: wk.type,
        remark: wk.note
      });
    }
    function collectFromTableObj(t0, knownUnitCount) {
      if (!t0 || !t0.activities || t0.activities.length < 5) return;
      if (t0.activities.length >= 28) {
        var uc = (typeof knownUnitCount === 'number' && knownUnitCount >= 4)
          ? knownUnitCount
          : Math.round(t0.activities.length / 7);
        if (uc < 4) uc = 11;
        for (var idx = 0; idx < t0.activities.length; idx++) {
          var cellActs = t0.activities[idx];
          if (!cellActs || !cellActs.length) continue;
          var dayIdx = Math.floor(idx / uc);
          var unitIdx = idx % uc;
          if (dayIdx < 0 || dayIdx > 6) continue;
          for (var a = 0; a < cellActs.length; a++) {
            collectActivity(cellActs[a], dayIdx, unitIdx);
          }
        }
      } else {
        for (var d = 0; d < Math.min(7, t0.activities.length); d++) {
          var dayUnits = t0.activities[d];
          if (!dayUnits || !dayUnits.length) continue;
          for (var u = 0; u < dayUnits.length; u++) {
            var acts = dayUnits[u];
            if (!acts || !acts.length) continue;
            for (var k = 0; k < acts.length; k++) {
              collectActivity(acts[k], d, u);
            }
          }
        }
      }
    }
    return { results: results, addUnique: addUnique, collectFromTableObj: collectFromTableObj };
  }

  function extractFromCourseTableHtml(html, collector) {
    var startIdx = html.indexOf('var table0 = new CourseTable');
    if (startIdx < 0) startIdx = html.indexOf('new CourseTable(');
    if (startIdx < 0) return;
    var endIdx = html.indexOf('table0.marshalTable', startIdx);
    if (endIdx < 0) endIdx = html.indexOf('fillTable(', startIdx);
    if (endIdx < 0) endIdx = html.indexOf('</script>', startIdx);
    if (endIdx < 0) return;
    var scriptBody = html.slice(startIdx, endIdx);
    try {
      var CourseTableShim = function(year, count) {
        this.year = year;
        this.activities = [];
        for (var i = 0; i < count; i++) this.activities[i] = [];
        this.marshalTable = function() {};
      };
      var TaskActivityShim = function(tId, tName, cId, cName, rId, rName, vWeeks) {
        this.teacherId = tId;
        this.teacherName = tName;
        this.courseId = cId;
        this.courseName = cName;
        this.roomId = rId;
        this.roomName = rName;
        this.vaildWeeks = vWeeks;
      };
      var underscoreShim = {
        filter: function(arr, fn) { return (arr || []).filter(fn); },
        reject: function(arr, fn) { return (arr || []).filter(function(x) { return !fn(x); }); },
        where: function(arr, props) {
          return (arr || []).filter(function(item) {
            for (var k in props) {
              if (props.hasOwnProperty(k) && item[k] !== props[k]) return false;
            }
            return true;
          });
        }
      };
      var runner = new Function(
        'CourseTable', 'TaskActivity', '_', 'fillTable',
        scriptBody + '; return { table0: typeof table0 !== "undefined" ? table0 : null, unitCount: typeof unitCount !== "undefined" ? unitCount : 11 };'
      );
      var out = runner(CourseTableShim, TaskActivityShim, underscoreShim, function() {});
      if (out && out.table0) {
        collector.collectFromTableObj(out.table0, out.unitCount);
      }
    } catch (e) {}
  }

  var windows = [window];
  try {
    for (var f = 0; f < window.frames.length; f++) {
      try { if (window.frames[f].document) windows.push(window.frames[f]); } catch (e) {}
    }
  } catch (e) {}
  var docs = windows.map(function(w) { return w.document; }).filter(Boolean);
  var collector = createCollector();

  // 引擎 1：尝试直接读取当前页 table0.activities（零网络请求）
  for (var wi = 0; wi < windows.length; wi++) {
    try {
      var win = windows[wi];
      if (win.table0 && win.table0.activities) {
        collector.collectFromTableObj(win.table0, win.unitCount);
      }
    } catch (e) {}
  }

  // 引擎 2：当前页 DOM 表格解析
  if (collector.results.length === 0) {
    for (var di = 0; di < docs.length; di++) {
      var tables = docs[di].getElementsByTagName('table');
      for (var ti = 0; ti < tables.length; ti++) {
        var tbl = tables[ti];
        var txt = tbl.innerText || '';
        if (txt.indexOf('星期一') === -1 || txt.indexOf('星期二') === -1) continue;
        var rows = tbl.rows;
        var spanGrid = [];
        var unitRowIdx = -1;
        for (var r = 0; r < rows.length; r++) {
          var rowText = rows[r].innerText || '';
          if (rowText.indexOf('星期一') >= 0 && rowText.indexOf('星期五') >= 0) {
            unitRowIdx = 0;
            continue;
          }
          if (unitRowIdx < 0) continue;
          if (!spanGrid[unitRowIdx]) spanGrid[unitRowIdx] = [];
          var colPtr = 0;
          var cells = rows[r].cells;
          for (var c = 0; c < cells.length; c++) {
            while (spanGrid[unitRowIdx][colPtr]) colPtr++;
            var cell = cells[c];
            var rSpan = cell.rowSpan || 1;
            var cSpan = cell.colSpan || 1;
            for (var rr = 0; rr < rSpan; rr++) {
              if (!spanGrid[unitRowIdx + rr]) spanGrid[unitRowIdx + rr] = [];
              for (var cc = 0; cc < cSpan; cc++) {
                spanGrid[unitRowIdx + rr][colPtr + cc] = true;
              }
            }
            if (colPtr >= 1 && colPtr <= 7) {
              var cellText = (cell.innerText || cell.textContent || '').trim();
              if (cellText.length > 3) {
                for (var sr = 0; sr < rSpan; sr++) {
                  var slot = slotFromUnit(unitRowIdx + sr);
                  var parsed = parseCellText(cellText, colPtr, slot);
                  for (var p = 0; p < parsed.length; p++) {
                    collector.addUnique(parsed[p]);
                  }
                }
              }
            }
            colPtr += cSpan;
          }
          unitRowIdx++;
        }
      }
    }
  }

  var detectedWeek = detectCurrentWeek(docs);
  if (collector.results.length > 0) {
    reportResult({ currentWeek: detectedWeek, courses: collector.results });
    return;
  }

  // 引擎 3：在 jwxt.masu.edu.cn 域内通过登录态 Cookie 后台拉取（带一次重试）
  function runDirectFetch(attempt) {
    fetch('/eams/courseTableForStd.action', { credentials: 'include' })
      .then(function(r) { return r.text(); })
      .then(function(metaHtml) {
        if (!detectedWeek) detectedWeek = detectWeekFromText(metaHtml);
        var idsMatch =
          metaHtml.match(/bg\.form\.addInput\s*\(\s*form\s*,\s*["']ids["']\s*,\s*["'](\d+)["']\s*\)/) ||
          metaHtml.match(/name=["']ids["'][^>]*value=["'](\d+)["']/i) ||
          metaHtml.match(/value=["'](\d+)["'][^>]*name=["']ids["']/i);
        var semMatch =
          metaHtml.match(/name=["']semester\.id["'][^>]*value=["'](\d+)["']/i) ||
          metaHtml.match(/value=["'](\d+)["'][^>]*name=["']semester\.id["']/i) ||
          metaHtml.match(/semesterCalendar\s*\(\s*\{[^}]*value\s*:\s*["'](\d+)["']/);
        if (!idsMatch) {
          reportResult({ currentWeek: detectedWeek, courses: [], error: '未获取到课表编号，请点开左侧「我的课表」后再点导课' });
          return;
        }
        var ids = idsMatch[1];
        var semId = semMatch ? semMatch[1] : '';
        var bodyStr = 'ignoreHead=1&setting.kind=std&startWeek=&semester.id=' + encodeURIComponent(semId) + '&ids=' + encodeURIComponent(ids);
        return fetch('/eams/courseTableForStd!courseTable.action', {
          method: 'POST',
          credentials: 'include',
          headers: { 'Content-Type': 'application/x-www-form-urlencoded; charset=UTF-8' },
          body: bodyStr
        }).then(function(r2) { return r2.text(); }).then(function(tableHtml) {
          extractFromCourseTableHtml(tableHtml, collector);
          if (!detectedWeek) {
            return fetch('/eams/home.action', { credentials: 'include' })
              .then(function(r3) { return r3.text(); })
              .then(function(homeHtml) {
                var w = detectWeekFromText(homeHtml.replace(/<[^>]+>/g, ' '));
                if (w) detectedWeek = w;
                reportResult({ currentWeek: detectedWeek, courses: collector.results });
              })
              .catch(function() {
                reportResult({ currentWeek: detectedWeek, courses: collector.results });
              });
          }
          reportResult({ currentWeek: detectedWeek, courses: collector.results });
        });
      })
      .catch(function() {
        if (attempt < 1) {
          setTimeout(function() { runDirectFetch(attempt + 1); }, 600);
        } else {
          reportResult({
            currentWeek: detectedWeek,
            courses: [],
            error: '登录态同步中，请稍等 1 秒再点「导课」（或先点左侧「我的课表」）'
          });
        }
      });
  }

  if (window.location && window.location.host && window.location.host.indexOf('jwxt.masu.edu.cn') >= 0 && typeof fetch === 'function') {
    runDirectFetch(0);
  } else {
    reportResult({ currentWeek: detectedWeek, courses: [], error: '请先登录并进入教务系统（jwxt.masu.edu.cn）后再点导课' });
  }
})();
""".trimIndent()

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun EamsImportOverlay(
    isDarkTheme: Boolean,
    onDismiss: () -> Unit,
    onExtracted: (EamsExtractResult) -> Unit
) {
    val context = LocalContext.current
    val palette = AppPalette.of(isDarkTheme)
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var defaultMobileUa by remember { mutableStateOf("") }
    var currentUrl by remember { mutableStateOf(EAMS_HOME_URL) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isExtracting by remember { mutableStateOf(false) }
    var isLoggedInEams by remember { mutableStateOf(false) }
    var isDesktopMode by remember { mutableStateOf(false) }
    var hasVisitedAuthPage by remember { mutableStateOf(false) }
    var autoRedirectedFromPortal by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }

    val onExtractedState = rememberUpdatedState(onExtracted)

    val jsBridge = remember {
        object {
            @JavascriptInterface
            fun onResult(jsonStr: String?) {
                mainHandler.post {
                    isExtracting = false
                    val (parsed, errorMsg) = parseBridgePayload(jsonStr)
                    if (parsed == null || parsed.courses.isEmpty()) {
                        Toast.makeText(
                            context,
                            errorMsg ?: "未检测到课表数据，请先登录并打开「我的课表」后再点导课",
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        onExtractedState.value(parsed)
                    }
                }
            }
        }
    }

    fun triggerExtract() {
        val wv = webViewRef ?: return
        if (isExtracting) return
        isExtracting = true
        wv.evaluateJavascript(EAMS_ASYNC_EXTRACT_JS, null)
    }

    fun toggleDesktopMode() {
        val wv = webViewRef ?: return
        isDesktopMode = !isDesktopMode
        wv.settings.userAgentString = if (isDesktopMode) DESKTOP_CHROME_UA else defaultMobileUa
        wv.reload()
        Toast.makeText(
            context,
            if (isDesktopMode) "已切换为电脑模式" else "已切换为手机模式",
            Toast.LENGTH_SHORT
        ).show()
    }

    fun openTimetableInsideShell() {
        val wv = webViewRef ?: return
        if (isLoggedInEams) {
            wv.evaluateJavascript(
                "(function(){if(window.bg&&typeof window.bg.Go==='function'&&document.getElementById('main')){window.bg.Go('/eams/courseTableForStd.action','main');}else{window.location.href='$EAMS_HOME_URL';}})();",
                null
            )
        } else {
            wv.loadUrl(EAMS_HOME_URL)
        }
    }

    BackHandler(enabled = true) {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onDismiss()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.removeJavascriptInterface(EAMS_BRIDGE_NAME)
            webViewRef?.stopLoading()
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    Surface(
        color = palette.containerBg,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // WakeUp 风格顶部地址栏：[关闭] [当前网址胶囊] [刷新]
            Surface(
                color = palette.topBarBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "关闭",
                                tint = palette.titleText
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = palette.elevatedBg,
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = currentUrl,
                                    fontSize = 12.sp,
                                    color = palette.secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(onClick = { webViewRef?.reload() }) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "刷新",
                                tint = palette.titleText
                            )
                        }
                    }
                    if (loadProgress in 1..99) {
                        LinearProgressIndicator(
                            progress = { loadProgress / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp),
                            color = palette.accentBlue,
                            trackColor = Color.Transparent
                        )
                    } else {
                        HorizontalDivider(color = palette.divider.copy(alpha = 0.5f), thickness = 0.5.dp)
                    }
                }
            }

            // 简洁指引条
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (isLoggedInEams) {
                            palette.accentGreen.copy(alpha = if (isDarkTheme) 0.18f else 0.11f)
                        } else {
                            palette.accentBlue.copy(alpha = if (isDarkTheme) 0.16f else 0.10f)
                        }
                    )
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(
                    text = if (isLoggedInEams) {
                        "已进入教务系统：可直接点右下角「导课」，或点「直达课表」查看后再导课"
                    } else {
                        "请先完成登录；进入教务系统后点击右下角蓝色「导课」按钮（不保存密码）"
                    },
                    fontSize = 11.sp,
                    color = if (isLoggedInEams) palette.accentGreen else palette.secondaryText
                )
            }

            // WebView 主区 + WakeUp 风格右下角悬浮「导课」按钮
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            defaultMobileUa = settings.userAgentString
                            // 清除历史可能残留的半截样式/脚本缓存，确保树维教务完整加载 CSS 与菜单
                            clearCache(true)
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            addJavascriptInterface(jsBridge, EAMS_BRIDGE_NAME)
                            settings.apply {
                                javaScriptEnabled = true
                                javaScriptCanOpenWindowsAutomatically = true
                                domStorageEnabled = true
                                databaseEnabled = true
                                loadsImagesAutomatically = true
                                blockNetworkImage = false
                                useWideViewPort = true
                                loadWithOverviewMode = true
                                setSupportZoom(true)
                                builtInZoomControls = true
                                displayZoomControls = false
                                mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                                cacheMode = WebSettings.LOAD_NO_CACHE
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    return false
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    CookieManager.getInstance().flush()
                                    val current = url ?: ""
                                    if (current.isNotBlank()) currentUrl = current
                                    val lower = current.lowercase()
                                    val isAuthUrl = lower.contains("authserver") ||
                                        lower.contains("/cas/") ||
                                        lower.contains("login") ||
                                        lower.contains("sso") ||
                                        lower.contains("idp")
                                    if (isAuthUrl) {
                                        hasVisitedAuthPage = true
                                    }
                                    val loggedIn = lower.contains("jwxt.masu.edu.cn/eams/") && !lower.contains("login")
                                    isLoggedInEams = loggedIn

                                    if (loggedIn && lower.contains("home.action")) {
                                        view?.evaluateJavascript(EAMS_SELF_REPAIR_JS, null)
                                    }

                                    // 手机端统一身份认证登录成功后若跳入「门户」，自动拉回教务系统
                                    if (!loggedIn && !isAuthUrl && hasVisitedAuthPage && !autoRedirectedFromPortal && current.startsWith("http")) {
                                        autoRedirectedFromPortal = true
                                        view?.loadUrl(EAMS_HOME_URL)
                                    }
                                }
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    loadProgress = newProgress
                                }
                            }
                            loadUrl(EAMS_HOME_URL)
                            webViewRef = this
                        }
                    },
                    update = { webViewRef = it }
                )

                // WakeUp 同款右下角悬浮圆形「导课」按钮
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 18.dp, bottom = 18.dp)
                        .size(62.dp)
                        .shadow(8.dp, CircleShape)
                        .clip(CircleShape)
                        .background(if (isExtracting) palette.accentBlue.copy(alpha = 0.7f) else palette.accentBlue)
                        .clickable(enabled = !isExtracting) { triggerExtract() },
                    contentAlignment = Alignment.Center
                ) {
                    if (isExtracting) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(24.dp)
                        )
                    } else {
                        Text(
                            text = "导课",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }

            // WakeUp 风格底部工具栏：[<]  [电脑模式]  [直达课表]  [清缓存刷新]
            Surface(
                color = palette.topBarBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.navigationBarsPadding()) {
                    HorizontalDivider(color = palette.divider.copy(alpha = 0.5f), thickness = 0.5.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (webViewRef?.canGoBack() == true) webViewRef?.goBack()
                            },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ArrowBack,
                                contentDescription = "上一页",
                                tint = palette.titleText
                            )
                        }

                        WakeUpActionPill(
                            text = if (isDesktopMode) "电脑模式·开" else "电脑模式",
                            active = isDesktopMode,
                            isDarkTheme = isDarkTheme,
                            onClick = { toggleDesktopMode() },
                            modifier = Modifier.weight(1f)
                        )

                        WakeUpActionPill(
                            text = if (isLoggedInEams) "直达课表" else "进入教务",
                            active = false,
                            isDarkTheme = isDarkTheme,
                            onClick = { openTimetableInsideShell() },
                            modifier = Modifier.weight(1f)
                        )

                        WakeUpActionPill(
                            text = "打不开",
                            active = false,
                            isDarkTheme = isDarkTheme,
                            onClick = { showHelpDialog = true },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

    if (showHelpDialog) {
        AlertDialog(
            onDismissRequest = { showHelpDialog = false },
            title = { Text("页面打不开？", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "1. 登录后若停在校园门户页，可点击底部「进入教务」；",
                        fontSize = 13.sp,
                        color = palette.secondaryText
                    )
                    Text(
                        text = "2. 若页面排版异常或白屏，可点击下方「清缓存重刷」；",
                        fontSize = 13.sp,
                        color = palette.secondaryText
                    )
                    Text(
                        text = "3. 校园网高峰期偶发超时，可切换流量或稍后重试。",
                        fontSize = 13.sp,
                        color = palette.secondaryText
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    webViewRef?.clearCache(true)
                    webViewRef?.loadUrl(EAMS_HOME_URL)
                    showHelpDialog = false
                    Toast.makeText(context, "已清理缓存并重新加载教务首页", Toast.LENGTH_SHORT).show()
                }) {
                    Text("清缓存重刷")
                }
            },
            dismissButton = {
                TextButton(onClick = { showHelpDialog = false }) {
                    Text("关闭")
                }
            }
        )
    }
}

@Composable
private fun WakeUpActionPill(
    text: String,
    active: Boolean,
    isDarkTheme: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = AppPalette.of(isDarkTheme)
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (active) palette.accentBlue.copy(alpha = 0.14f) else palette.cardBg,
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(18.dp))
            .border(
                width = 0.8.dp,
                color = if (active) palette.accentBlue else palette.divider,
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
            Text(
                text = text,
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = if (active) palette.accentBlue else palette.titleText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun parseBridgePayload(rawJson: String?): Pair<EamsExtractResult?, String?> {
    if (rawJson.isNullOrBlank() || rawJson == "null") return null to null
    return try {
        val root = JSONObject(rawJson)
        val errorMsg = root.optString("error", "").takeIf { it.isNotBlank() }
        val detectedWeek = if (root.isNull("currentWeek")) null else root.optInt("currentWeek", -1).takeIf { it in 1..20 }
        val arr = root.optJSONArray("courses") ?: return EamsExtractResult(detectedWeek, emptyList()) to errorMsg

        val courses = mutableListOf<ScheduleItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val title = obj.optString("title", "").trim()
            if (title.isBlank()) continue
            val day = obj.optInt("dayOfWeek", 1).coerceIn(1, 7)
            val slot = obj.optInt("sectionSlot", 0).coerceIn(0, 4)
            val startW = obj.optInt("startWeek", 1).coerceIn(1, 20)
            val endW = obj.optInt("endWeek", 20).coerceIn(startW, 20)
            val weekType = obj.optInt("weekType", 0).coerceIn(0, 2)
            courses.add(
                ScheduleItem(
                    title = title,
                    location = obj.optString("location", "校内").ifBlank { "校内" },
                    time = obj.optString("time", "08:20 - 09:55"),
                    type = "课程",
                    remark = obj.optString("remark", ""),
                    dayOfWeek = day,
                    sectionSlot = slot,
                    startWeek = startW,
                    endWeek = endW,
                    weekType = weekType,
                    teacher = obj.optString("teacher", "")
                )
            )
        }
        EamsExtractResult(detectedWeek = detectedWeek, courses = courses) to errorMsg
    } catch (_: Exception) {
        null to null
    }
}
