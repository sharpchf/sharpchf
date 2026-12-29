(function () {
  "use strict";

  const Sim = window.ExamSim;

  const PROGRAMS = [
    {
      id: "q1",
      tab: "第1题 不同数字个数",
      title: "第1题　统计算法：不同数字的个数",
      problem:
        "程序从键盘读入整数 n，从个位开始逐位拆开，用列表 a 统计 0～9 各出现几次。某个数字第一次出现时，c 加 1。最后输出的 c 就是 n 中不同数字的个数。题目问：输出为 5 时，键盘输入是哪一项。",
      original: [
        "a = [0]*10",
        "c = 0",
        "n = int(input())",
        "while n > 0:",
        "    a[n % 10] += 1",
        "    if a[n % 10] == 1:",
        "        c += 1",
        "    n //= 10",
        "print(c)",
      ],
      exec: [
        "a = [0]*10",
        "c = 0",
        "n = int(input())",
        "while n > 0:",
        "    a[n % 10] += 1",
        "    if a[n % 10] == 1:",
        "        c += 1",
        "    n //= 10",
        "print(c)",
      ],
    },
    {
      id: "q2a",
      tab: "第2(1)题 湿度异常统计",
      title: "第2(1)题　Pandas：找出 6 月异常最多的监测点",
      problem:
        "正常湿度范围为 60～80。程序先取出 6 月数据，再筛出超标记录，按监测点统计异常次数，找出次数最多的监测点，最后按日统计并绘制柱形图。原题①②③为单选填空，演示时使用参考答案 F、D、B。",
      original: [
        "import pandas as pd",
        "import matplotlib.pyplot as plt",
        'df=pd.read_excel("humdata.xlsx")',
        "df1=df[df.月==6]",
        'df2=df1[(df1["湿度"]<60) | (df1["湿度"]>80)]',
        "#筛选df1中湿度值超出正常范围的数据",
        "df_g=______①______",
        "df_sort=______②______",
        "#将df_sort首行的监测点存入p，代码略",
        "df3=______③______",
        'df3_g=df3.groupby("日",as_index=False).count()',
        'plt.bar(df3_g["日"],df3_g["湿度"])',
        "#设置绘图参数，显示如图b所示的柱形图，代码略",
      ],
      exec: [
        "import pandas as pd",
        "import matplotlib.pyplot as plt",
        'df=pd.read_excel("humdata.xlsx")',
        "df1=df[df.月==6]",
        'df2=df1[(df1["湿度"]<60) | (df1["湿度"]>80)]',
        "#筛选df1中湿度值超出正常范围的数据",
        'df_g=df2.groupby("监测点",as_index=False).count()',
        'df_sort=df_g.sort_values("湿度",ascending=False)',
        "#将df_sort首行的监测点存入p，代码略",
        "df3=df2[df2.监测点==p]",
        'df3_g=df3.groupby("日",as_index=False).count()',
        'plt.bar(df3_g["日"],df3_g["湿度"])',
        "#设置绘图参数，显示如图b所示的柱形图，代码略",
      ],
      fills: [6, 7, 9],
    },
    {
      id: "q2b",
      tab: "第2(2)题 滑动窗口",
      title: "第2(2)题　长度为 5 的合法窗口，平均湿度最大",
      problem:
        "在湿度序列中找长度为 5 的连续子序列，要求 5 个值都在 60～80 内，并且平均湿度最大；若有多个，取最早出现的。程序用滑动窗口维护窗口和 sum 与异常个数 count。题目保证至少存在一个有效解。",
      original: [
        "max = -1",
        "count = sum = 0",
        "for i in range(5):",
        "    sum += ______①______",
        "    if not (60 <= data[i] <= 80):",
        "        count += 1",
        "if count == 0:",
        "    max = sum",
        "    start = 0",
        "i = 1",
        "while i <= len(data) - 5:  #此处while处于最外层",
        "    sum -= data[i-1]",
        "    if not (60 <= data[i-1] <= 80):",
        "        count -= 1",
        "    ______②______",
        "    if not (60 <= data[i+4] <= 80):",
        "        count += 1",
        "    if ______③______:",
        "        max = sum",
        "        start = i",
        "    i += 1",
        'print("最高平均湿度值："+str(max/5)+"，起始下标："+str(start))',
      ],
      exec: [
        "max = -1",
        "count = sum = 0",
        "for i in range(5):",
        "    sum += data[i]",
        "    if not (60 <= data[i] <= 80):",
        "        count += 1",
        "if count == 0:",
        "    max = sum",
        "    start = 0",
        "i = 1",
        "while i <= len(data) - 5:  #此处while处于最外层",
        "    sum -= data[i-1]",
        "    if not (60 <= data[i-1] <= 80):",
        "        count -= 1",
        "    sum += data[i+4]",
        "    if not (60 <= data[i+4] <= 80):",
        "        count += 1",
        "    if count == 0 and sum > max:",
        "        max = sum",
        "        start = i",
        "    i += 1",
        'print("最高平均湿度值："+str(max/5)+"，起始下标："+str(start))',
      ],
      fills: [3, 14, 17],
    },
    {
      id: "q3",
      tab: "第3题 设备开机时长",
      title: "第3题　统计截止 t 时刻的开机总时长",
      problem:
        "设备名形如 A0、A1。每条记录 [设备名, 时刻] 表示该设备在这一时刻开机或关机，状态来回切换。每天开始时全部关机。程序用 ans[i] = [累计时长, 最近开机时刻] 记录状态，-1 表示当前关机。试卷示例在 t=50 时总时长为 80。",
      original: [
        "ans = []",
        "for i in range(n):",
        "    ans.append([0,-1])  #为ans追加一个元素[0,-1]",
        "for i in range(len(data)):",
        "    cname = data[i][0]",
        "    ______①______",
        "    if ans[num][1]==-1:",
        "        ans[num][1] = data[i][1]",
        "    else:",
        "        ______②______",
        "        ans[num][1] = -1",
        "sum=0",
        "for i in range(n):",
        "    if ______③______:",
        "        ans[i][0]+= t -ans[i][1]",
        "    sum += ans[i][0]",
        'print("开机总时长：",sum)',
      ],
      exec: [
        "ans = []",
        "for i in range(n):",
        "    ans.append([0,-1])  #为ans追加一个元素[0,-1]",
        "for i in range(len(data)):",
        "    cname = data[i][0]",
        "    num = int(cname[1:])",
        "    if ans[num][1]==-1:",
        "        ans[num][1] = data[i][1]",
        "    else:",
        "        ans[num][0] += data[i][1] - ans[num][1]",
        "        ans[num][1] = -1",
        "sum=0",
        "for i in range(n):",
        "    if ans[i][1] != -1:",
        "        ans[i][0]+= t -ans[i][1]",
        "    sum += ans[i][0]",
        'print("开机总时长：",sum)',
      ],
      fills: [5, 9, 13],
    },
  ];

  const els = {
    tabs: document.getElementById("tabs"),
    problem: document.getElementById("problem"),
    inputs: document.getElementById("inputs"),
    orig: document.getElementById("orig-code"),
    exec: document.getElementById("exec-code"),
    vars: document.getElementById("vars"),
    explain: document.getElementById("explain"),
    output: document.getElementById("output"),
    viz: document.getElementById("viz"),
    vizCaption: document.getElementById("viz-caption"),
    error: document.getElementById("error"),
    stepLabel: document.getElementById("step-label"),
    statusLabel: document.getElementById("status-label"),
    progress: document.getElementById("progress-bar"),
    lineLabel: document.getElementById("line-label"),
    speed: document.getElementById("speed"),
    reset: document.getElementById("btn-reset"),
    prev: document.getElementById("btn-prev"),
    next: document.getElementById("btn-next"),
    play: document.getElementById("btn-play"),
  };

  const state = {
    programId: "q1",
    steps: [],
    index: 0,
    playing: false,
    timer: null,
    q1n: 876985,
    q2bText: Sim.DEFAULT_WINDOW_DATA.join(", "),
    q3n: Sim.DEFAULT_Q3.n,
    q3t: Sim.DEFAULT_Q3.t,
    q3Text: Sim.DEFAULT_Q3.records
      .map(function (row) {
        return row[0] + "," + row[1];
      })
      .join("\n"),
  };

  function currentProgram() {
    return PROGRAMS.find(function (item) {
      return item.id === state.programId;
    });
  }

  function showError(message) {
    els.error.hidden = !message;
    els.error.textContent = message || "";
  }

  function stopPlay() {
    state.playing = false;
    els.play.textContent = "自动播放";
    if (state.timer) {
      clearTimeout(state.timer);
      state.timer = null;
    }
  }

  function buildSteps() {
    const id = state.programId;
    if (id === "q1") return Sim.traceQ1(state.q1n);
    if (id === "q2a") return Sim.traceQ2a();
    if (id === "q2b") return Sim.traceQ2b(Sim.parseNumberList(state.q2bText));
    return Sim.traceQ3(state.q3n, state.q3t, Sim.parseRecords(state.q3Text));
  }

  function resetTrace() {
    stopPlay();
    try {
      state.steps = buildSteps();
      state.index = 0;
      showError("");
    } catch (err) {
      state.steps = [];
      state.index = 0;
      showError(err.message || String(err));
    }
    render();
  }

  function renderTabs() {
    els.tabs.innerHTML = "";
    PROGRAMS.forEach(function (program) {
      const btn = document.createElement("button");
      btn.type = "button";
      btn.textContent = program.tab;
      btn.className = program.id === state.programId ? "active" : "";
      btn.addEventListener("click", function () {
        state.programId = program.id;
        renderProblem();
        renderInputs();
        resetTrace();
      });
      els.tabs.appendChild(btn);
    });
  }

  function renderProblem() {
    const program = currentProgram();
    els.problem.innerHTML =
      "<h2>" + program.title + "</h2><p>" + program.problem + "</p>";
  }

  function field(label, control, wide) {
    const wrap = document.createElement("div");
    wrap.className = "field" + (wide ? " wide" : "");
    const lab = document.createElement("label");
    lab.textContent = label;
    wrap.appendChild(lab);
    wrap.appendChild(control);
    return wrap;
  }

  function renderInputs() {
    els.inputs.innerHTML = "";
    if (state.programId === "q1") {
      const input = document.createElement("input");
      input.type = "number";
      input.id = "q1-input";
      input.value = String(state.q1n);
      input.addEventListener("change", function () {
        state.q1n = input.value;
        resetTrace();
      });
      els.inputs.appendChild(field("键盘输入 n", input));

      const chips = document.createElement("div");
      chips.className = "chip-row";
      Sim.q1Options().forEach(function (opt) {
        const btn = document.createElement("button");
        btn.type = "button";
        btn.textContent = opt.key + ". " + opt.value + " → " + opt.unique + " 个不同数字";
        btn.addEventListener("click", function () {
          state.q1n = opt.value;
          renderInputs();
          resetTrace();
        });
        chips.appendChild(btn);
      });
      els.inputs.appendChild(field("题目选项（可直接点选）", chips, true));
    } else if (state.programId === "q2a") {
      const note = document.createElement("p");
      note.className = "note";
      note.textContent =
        "原 Excel 未随试卷提供。这里按试卷表头生成示例数据：含 1 月、12 月记录，以及 4 个监测点整个 6 月的多次采样。流程与原程序一致。";
      els.inputs.appendChild(note);
    } else if (state.programId === "q2b") {
      const area = document.createElement("textarea");
      area.id = "q2b-input";
      area.value = state.q2bText;
      area.addEventListener("change", function () {
        state.q2bText = area.value;
        resetTrace();
      });
      els.inputs.appendChild(field("湿度序列 data（至少 5 个，逗号或空格分隔）", area, true));
    } else {
      const nInput = document.createElement("input");
      nInput.type = "number";
      nInput.id = "q3-n";
      nInput.value = String(state.q3n);
      nInput.addEventListener("change", function () {
        state.q3n = nInput.value;
        resetTrace();
      });
      const tInput = document.createElement("input");
      tInput.type = "number";
      tInput.id = "q3-t";
      tInput.value = String(state.q3t);
      tInput.addEventListener("change", function () {
        state.q3t = tInput.value;
        resetTrace();
      });
      const area = document.createElement("textarea");
      area.id = "q3-input";
      area.value = state.q3Text;
      area.addEventListener("change", function () {
        state.q3Text = area.value;
        resetTrace();
      });
      els.inputs.appendChild(field("设备数量 n", nInput));
      els.inputs.appendChild(field("截止时刻 t", tInput));
      els.inputs.appendChild(field("开关机记录，每行：设备名,时刻", area, true));
    }
  }

  function renderCode(target, lines, activeLine, fills, markFill) {
    target.innerHTML = "";
    lines.forEach(function (text, index) {
      const row = document.createElement("div");
      row.className = "line";
      if (index === activeLine) row.classList.add("active");
      if (!markFill && /______/.test(text)) row.classList.add("blank");
      if (markFill && fills && fills.indexOf(index) !== -1) row.classList.add("fill");
      const no = document.createElement("span");
      no.className = "no";
      no.textContent = String(index + 1);
      const src = document.createElement("span");
      src.className = "src";
      src.textContent = text;
      row.appendChild(no);
      row.appendChild(src);
      target.appendChild(row);
    });
  }

  function formatValue(value) {
    if (value === null || value === undefined || value === "") return "—";
    if (typeof value === "object") return JSON.stringify(value);
    return String(value);
  }

  function renderVars(step) {
    els.vars.innerHTML = "";
    if (!step) return;
    Object.keys(step.vars).forEach(function (key) {
      if (key === "data" && Array.isArray(step.vars[key]) && step.vars[key].length > 12) {
        return;
      }
      const row = document.createElement("div");
      const dt = document.createElement("dt");
      const dd = document.createElement("dd");
      dt.textContent = key;
      dd.textContent = formatValue(step.vars[key]);
      row.appendChild(dt);
      row.appendChild(dd);
      els.vars.appendChild(row);
    });
  }

  function el(tag, className, text) {
    const node = document.createElement(tag);
    if (className) node.className = className;
    if (text != null) node.textContent = text;
    return node;
  }

  function renderQ1(viz) {
    const wrap = el("div");
    wrap.appendChild(el("p", "note", "从右往左拆数字。下方 10 个桶对应 a[0] 到 a[9]。"));
    const digits = el("div", "digit-row");
    const text = String(viz.input);
    let processed = 0;
    if (viz.n != null && viz.input > 0) {
      processed = viz.n === 0 ? text.length : Math.max(0, text.length - String(viz.n).length);
    }
    const currentIndex = viz.n != null && viz.n > 0 ? text.length - processed - 1 : -1;
    text.split("").forEach(function (ch, idx) {
      const box = el("div", "digit");
      if (idx === currentIndex && viz.digit != null) box.classList.add("hot");
      if (idx >= text.length - processed) box.style.opacity = "0.35";
      box.appendChild(el("strong", "", ch));
      box.appendChild(el("small", "", idx >= text.length - processed ? "已处理" : "未处理"));
      digits.appendChild(box);
    });
    wrap.appendChild(digits);

    const buckets = el("div", "bucket-row");
    const arr = viz.a || [0, 0, 0, 0, 0, 0, 0, 0, 0, 0];
    arr.forEach(function (count, digit) {
      const box = el("div", "bucket" + (count > 0 ? " seen" : "") + (viz.digit === digit ? " hot" : ""));
      box.appendChild(el("strong", "", String(count)));
      box.appendChild(el("small", "", "数字 " + digit));
      buckets.appendChild(box);
    });
    wrap.appendChild(el("p", "note", "不同数字个数 c = " + (viz.c == null ? "—" : viz.c)));
    wrap.appendChild(buckets);
    els.vizCaption.textContent = "逐位拆分与计数桶";
    els.viz.appendChild(wrap);
  }

  function tableFromRows(rows, columns, limit) {
    const wrap = el("div", "table-wrap");
    const table = document.createElement("table");
    const thead = document.createElement("thead");
    const hr = document.createElement("tr");
    columns.forEach(function (col) {
      hr.appendChild(el("th", "", col));
    });
    thead.appendChild(hr);
    table.appendChild(thead);
    const tbody = document.createElement("tbody");
    rows.slice(0, limit || 40).forEach(function (row) {
      const tr = document.createElement("tr");
      if (row.湿度 != null && Sim.isAbnormal(row.湿度) && columns.indexOf("湿度") !== -1 && row.月 != null) {
        tr.className = "abnormal";
      }
      columns.forEach(function (col) {
        tr.appendChild(el("td", "", String(row[col])));
      });
      tbody.appendChild(tr);
    });
    table.appendChild(tbody);
    wrap.appendChild(table);
    return wrap;
  }

  function renderQ2a(viz) {
    const stages = [
      ["raw", "读入"],
      ["june", "筛6月"],
      ["abnormal", "筛异常"],
      ["group", "按点计数"],
      ["sort", "降序排序"],
      ["pick", "得到p"],
      ["point", "取出该点"],
      ["daily", "按日计数"],
      ["chart", "柱形图"],
    ];
    const pipe = el("div", "pipeline");
    const order = stages.map(function (item) { return item[0]; });
    const current = order.indexOf(viz.stage);
    stages.forEach(function (item, idx) {
      pipe.appendChild(el("span", idx <= current ? "on" : "", item[1]));
    });
    els.viz.appendChild(pipe);

    if (viz.stage === "raw") {
      els.viz.appendChild(el("p", "note", "原始表示例，共 " + viz.df.length + " 行。红色行为湿度超标记录。"));
      els.viz.appendChild(tableFromRows(viz.df, ["监测点", "月", "日", "时", "湿度"], 36));
    } else if (viz.stage === "june") {
      els.viz.appendChild(el("p", "note", "df1：仅保留 6 月，共 " + viz.df1.length + " 行。"));
      els.viz.appendChild(tableFromRows(viz.df1, ["监测点", "月", "日", "时", "湿度"], 36));
    } else if (viz.stage === "abnormal") {
      els.viz.appendChild(el("p", "note", "df2：6 月异常记录，共 " + viz.df2.length + " 行。"));
      els.viz.appendChild(tableFromRows(viz.df2, ["监测点", "月", "日", "时", "湿度"], 36));
    } else if (viz.stage === "group" || viz.stage === "sort" || viz.stage === "pick") {
      const rows = viz.stage === "group" ? viz.df_g : viz.df_sort;
      els.viz.appendChild(
        el(
          "p",
          "note",
          viz.stage === "group"
            ? "df_g：每个监测点的异常次数（显示在“湿度”列）。"
            : "按异常次数降序后，第一名是 " + (viz.p || rows[0].监测点) + "。"
        )
      );
      els.viz.appendChild(tableFromRows(rows, ["监测点", "湿度"], 10));
    } else if (viz.stage === "point") {
      els.viz.appendChild(el("p", "note", "df3：监测点 " + viz.p + " 的 6 月异常记录，共 " + viz.df3.length + " 行。"));
      els.viz.appendChild(tableFromRows(viz.df3, ["监测点", "月", "日", "时", "湿度"], 36));
    } else {
      els.viz.appendChild(el("p", "note", (viz.p || "该监测点") + " 在 6 月每天的异常次数。"));
      if (viz.stage === "daily") {
        els.viz.appendChild(tableFromRows(viz.df3_g, ["日", "湿度"], 30));
      }
      const chart = el("div", "chart");
      const max = Math.max.apply(
        null,
        viz.df3_g.map(function (row) { return row.湿度; }).concat([1])
      );
      viz.df3_g.forEach(function (row) {
        const bar = el("div", "bar");
        bar.style.height = Math.max(4, (row.湿度 / max) * 160) + "px";
        bar.title = row.日 + "日：" + row.湿度 + " 次";
        bar.appendChild(el("span", "", String(row.日)));
        chart.appendChild(bar);
      });
      els.viz.appendChild(chart);
    }
    els.vizCaption.textContent = "Pandas 筛选、分组与柱形图";
  }

  function renderQ2b(viz) {
    const row = el("div", "window-row");
    viz.data.forEach(function (value, index) {
      const cell = el("div", "cell " + (Sim.isAbnormal(value) || value < 60 || value > 80 ? "bad" : "good"));
      if (value >= 60 && value <= 80) {
        cell.className = "cell good";
      } else {
        cell.className = "cell bad";
      }
      if (viz.windowStart != null && index >= viz.windowStart && index <= viz.windowStart + 4) {
        cell.classList.add("in-window");
      }
      if (viz.start != null && viz.max > 0 && index >= viz.start && index <= viz.start + 4) {
        cell.classList.add("best");
      }
      cell.appendChild(el("strong", "", String(value)));
      cell.appendChild(el("small", "", String(index)));
      row.appendChild(cell);
    });
    els.viz.appendChild(el("p", "note", "蓝框是当前窗口，绿边是目前最优窗口。红色表示超出 60～80。"));
    els.viz.appendChild(row);
    els.viz.appendChild(
      el(
        "p",
        "note",
        "sum = " +
          formatValue(viz.sum) +
          "，count = " +
          formatValue(viz.count) +
          "，max = " +
          formatValue(viz.max) +
          "，start = " +
          formatValue(viz.start)
      )
    );
    els.vizCaption.textContent = "滑动窗口与合法区间";
  }

  function renderQ3(viz) {
    els.viz.appendChild(el("p", "note", "绿色条表示开机时段。红色竖线表示当前处理到的时刻。"));
    const list = el("div", "timeline");
    const maxT = Math.max(viz.t, 1);
    (viz.timeline || []).forEach(function (device) {
      const row = el("div", "device");
      row.appendChild(el("strong", "", device.name));
      const track = el("div", "track");
      (device.segments || []).forEach(function (seg) {
        const bar = el("div", "seg");
        bar.style.left = (seg[0] / maxT) * 100 + "%";
        bar.style.width = ((seg[1] - seg[0]) / maxT) * 100 + "%";
        track.appendChild(bar);
      });
      if (device.on && device.start != null) {
        const bar = el("div", "seg");
        const end = viz.eventIndex >= 0 && viz.data[viz.eventIndex] ? viz.data[viz.eventIndex][1] : device.start;
        bar.style.left = (device.start / maxT) * 100 + "%";
        bar.style.width = Math.max(1, ((Math.max(end, device.start) - device.start) / maxT) * 100) + "%";
        bar.style.opacity = "0.55";
        track.appendChild(bar);
      }
      if (viz.eventIndex >= 0 && viz.data[viz.eventIndex]) {
        const cursor = el("div", "cursor");
        cursor.style.left = (viz.data[Math.min(viz.eventIndex, viz.data.length - 1)][1] / maxT) * 100 + "%";
        track.appendChild(cursor);
      }
      row.appendChild(track);
      row.appendChild(el("span", "", "累计 " + (device.total || 0) + (device.on ? " · 开机中" : "")));
      list.appendChild(row);
    });
    els.viz.appendChild(list);

    const rec = el("div", "table-wrap");
    const table = document.createElement("table");
    table.innerHTML = "<thead><tr><th>#</th><th>设备</th><th>时刻</th><th>含义</th></tr></thead>";
    const tbody = document.createElement("tbody");
    viz.data.forEach(function (item, idx) {
      const tr = document.createElement("tr");
      if (idx === viz.eventIndex) tr.style.background = "#f8e6cc";
      tr.appendChild(el("td", "", String(idx + 1)));
      tr.appendChild(el("td", "", item[0]));
      tr.appendChild(el("td", "", String(item[1])));
      tr.appendChild(el("td", "", idx === viz.eventIndex ? "当前记录" : "开关切换"));
      tbody.appendChild(tr);
    });
    table.appendChild(tbody);
    rec.appendChild(table);
    els.viz.appendChild(rec);
    els.vizCaption.textContent = "设备开关时间轴";
  }

  function renderViz(step) {
    els.viz.innerHTML = "";
    if (!step) {
      els.viz.appendChild(el("p", "note", "还没有可显示的状态。"));
      return;
    }
    const viz = step.viz;
    if (viz.type === "q1") renderQ1(viz);
    else if (viz.type === "q2a") renderQ2a(viz);
    else if (viz.type === "q2b") renderQ2b(viz);
    else renderQ3(viz);
  }

  function render() {
    renderTabs();
    const program = currentProgram();
    const step = state.steps[state.index] || null;
    const active = step ? step.line : -1;
    renderCode(els.orig, program.original, active, program.fills, false);
    renderCode(els.exec, program.exec, active, program.fills, true);
    els.explain.textContent = step ? step.explain : "当前输入无法生成执行过程。";
    renderVars(step);
    const output =
      step && (step.vars.output || (step.vars.c != null && state.programId === "q1" && state.index === state.steps.length - 1 ? step.vars.c : ""));
    if (state.programId === "q1" && step && step.line === 8) {
      els.output.textContent = String(step.vars.c);
    } else if (step && step.vars.output) {
      els.output.textContent = step.vars.output;
    } else if (step && step.vars.sum != null && state.programId === "q3" && state.index === state.steps.length - 1) {
      els.output.textContent = "开机总时长： " + step.vars.sum;
    } else {
      els.output.textContent = "（尚无）";
    }
    els.stepLabel.textContent = "步骤 " + (state.steps.length ? state.index + 1 : 0) + " / " + state.steps.length;
    els.statusLabel.textContent = !state.steps.length
      ? "无法执行"
      : state.index === 0
        ? "尚未开始"
        : state.index === state.steps.length - 1
          ? "执行结束"
          : "执行中";
    els.progress.style.width = state.steps.length
      ? ((state.index + 1) / state.steps.length) * 100 + "%"
      : "0%";
    els.lineLabel.textContent = active >= 0 ? "当前执行第 " + (active + 1) + " 行" : "尚未进入代码";
    els.prev.disabled = state.index <= 0;
    els.next.disabled = !state.steps.length || state.index >= state.steps.length - 1;
    renderViz(step);
  }

  function go(delta) {
    if (!state.steps.length) return;
    state.index = Math.max(0, Math.min(state.steps.length - 1, state.index + delta));
    if (state.index === state.steps.length - 1) stopPlay();
    render();
  }

  function playLoop() {
    if (!state.playing) return;
    if (state.index >= state.steps.length - 1) {
      stopPlay();
      render();
      return;
    }
    go(1);
    const delay = 1600 - Number(els.speed.value);
    state.timer = setTimeout(playLoop, Math.max(180, delay));
  }

  els.reset.addEventListener("click", resetTrace);
  els.prev.addEventListener("click", function () {
    stopPlay();
    go(-1);
  });
  els.next.addEventListener("click", function () {
    stopPlay();
    go(1);
  });
  els.play.addEventListener("click", function () {
    if (state.playing) {
      stopPlay();
      return;
    }
    if (state.index >= state.steps.length - 1) state.index = 0;
    state.playing = true;
    els.play.textContent = "暂停";
    playLoop();
  });

  document.addEventListener("keydown", function (event) {
    if (event.target && /INPUT|TEXTAREA/.test(event.target.tagName)) return;
    if (event.key === "ArrowRight") {
      event.preventDefault();
      stopPlay();
      go(1);
    } else if (event.key === "ArrowLeft") {
      event.preventDefault();
      stopPlay();
      go(-1);
    } else if (event.key === " ") {
      event.preventDefault();
      els.play.click();
    }
  });

  renderProblem();
  renderInputs();
  resetTrace();
})();
