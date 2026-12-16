package com.vmb.auto;

import android.webkit.WebView;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;

/**
 * 一个窗口的完整脚本运行上下文。
 *
 * 4.14.85 及以前，脚本状态全部挂在 MainActivity 的全局字段上：
 * 一个 running、一个 runIdx、一个 stepTok、一个 web。
 * 结果就是多窗口只能“切着跑”，不能“同时跑”。
 *
 * 这个类把每个窗口的运行状态独立出来。窗口 A 和窗口 B 各有自己的：
 * 步骤游标、暂停/页面等待、调度令牌、循环轮数、失败计数、重复计数、
 * 运行计划、绑定脚本和运行时间。
 */
public class RunCtx {

    // ---- 窗口身份 ----
    public int win = -1;
    public WebView wv;
    public String name = "";
    public String url = "";
    public String proxy = "";
    public JSONArray scriptSteps;      // 这份脚本的原始步骤（可与其他窗口不同）
    public JSONObject scriptData;      // 这份脚本的循环/延迟等配置

    // ---- 执行计划 ----
    public JSONArray runSteps;
    public int idx = 0;
    public int loopDone = 0;
    public int stepRepDone = 0;
    public int failIdx = -1;
    public String failReason = "";
    public int failCount = 0;
    public int navTimeouts = 0;
    public int retryLeft = 0;          // 本窗本页剩余的自动重载次数
    public String retryUrl = "";       // 正在重试的地址，防止换页后误用旧计数
    public int okRound = 0;
    public int failRound = 0;
    public int skippedSteps = 0;
    public boolean singleMode = false;
    public boolean failPhaseDone = false;
    public int markSteps = -1;
    public ArrayList<String> failLines = new ArrayList<String>();
    public HashMap<String, Integer> stepRuns = new HashMap<String, Integer>();
    public HashMap<Integer, Integer> repLeft = new HashMap<Integer, Integer>();
    public HashSet<Integer> doneSet = new HashSet<Integer>();
    public int hlIdx = -1;

    // ---- 调度状态 ----
    public boolean running = false;
    public boolean paused = false;
    public boolean stepPending = false;
    public boolean waitingPage = false;
    public int stepTok = 0;
    public int scriptToken = 0;
    public long runStartMs = 0;
    public long roundStartMs = 0;
    public long loadAt = 0;

    // ---- 批量与启动 ----
    public boolean batch = false;
    public int batchOrder = 0;
    public boolean startAfterLoad = false;
    public boolean ended = false;
    public boolean noSpawn = false;   // 子窗口不再继续开新窗口，避免同脚本递归爆炸

    public boolean isAlive() {
        return running && !ended && win >= 0;
    }
}
