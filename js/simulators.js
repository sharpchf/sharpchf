(function (root) {
  "use strict";

  function clone(value) {
    return JSON.parse(JSON.stringify(value));
  }

  function uniqueDigits(n) {
    const seen = new Set(String(Math.abs(Number(n))).replace(/^0+/, "") || "0");
    if (Number(n) === 0) return 0;
    return seen.size;
  }

  function q1Options() {
    return [
      { key: "A", value: 975357 },
      { key: "B", value: 876985 },
      { key: "C", value: 808890 },
      { key: "D", value: 4326479 },
    ].map(function (item) {
      return {
        key: item.key,
        value: item.value,
        unique: uniqueDigits(item.value),
      };
    });
  }

  function traceQ1(rawN) {
    const inputText = String(rawN).trim();
    const n0 = parseInt(inputText, 10);
    if (!Number.isFinite(n0)) {
      throw new Error("请输入一个整数");
    }
    const steps = [];
    const state = {
      a: null,
      c: null,
      n: null,
      digit: null,
      output: "",
      input: n0,
    };

    function snap(line, explain, extra) {
      steps.push({
        line: line,
        explain: explain,
        vars: clone(state),
        viz: Object.assign(
          {
            type: "q1",
            a: state.a ? state.a.slice() : null,
            c: state.c,
            n: state.n,
            digit: state.digit,
            input: n0,
          },
          extra || {}
        ),
      });
    }

    snap(-1, "程序尚未开始。准备读入整数 n。");
    state.a = [0, 0, 0, 0, 0, 0, 0, 0, 0, 0];
    snap(0, "创建长度为 10 的列表 a，用来统计数字 0～9 各出现了几次。");
    state.c = 0;
    snap(1, "c 用来记录已经出现过的不同数字个数，初值为 0。");
    state.n = n0;
    snap(2, "从键盘读入 n = " + n0 + "。接下来从个位开始逐位拆开。");

    if (state.n <= 0) {
      snap(3, "判断 while n > 0：此时 n = " + state.n + "，条件不成立，循环不执行。");
    }

    while (state.n > 0) {
      snap(3, "判断 while n > 0：此时 n = " + state.n + "，条件成立，进入循环。");
      state.digit = state.n % 10;
      state.a[state.digit] += 1;
      snap(
        4,
        "取出当前个位 " +
          state.digit +
          "，执行 a[" +
          state.digit +
          "] += 1，该数字出现次数变为 " +
          state.a[state.digit] +
          "。"
      );
      if (state.a[state.digit] === 1) {
        snap(
          5,
          "判断 a[" + state.digit + "] == 1：成立，说明数字 " + state.digit + " 是第一次出现。"
        );
        state.c += 1;
        snap(6, "c += 1，不同数字个数变为 " + state.c + "。");
      } else {
        snap(
          5,
          "判断 a[" +
            state.digit +
            "] == 1：不成立，数字 " +
            state.digit +
            " 之前已经出现过，c 不变。"
        );
      }
      const before = state.n;
      state.n = Math.floor(state.n / 10);
      snap(7, "n //= 10，去掉已经处理的个位：" + before + " → " + state.n + "。");
    }

    if (n0 > 0) {
      snap(3, "判断 while n > 0：此时 n = 0，条件不成立，循环结束。");
    }
    state.output = String(state.c);
    snap(8, "输出 c = " + state.c + "。也就是 " + n0 + " 中不同数字的个数。");
    return steps;
  }

  function makeHumidityRows() {
    const rows = [];
    const examHead = [
      ["监测点1", 1, 1, 0, 80],
      ["监测点2", 1, 1, 0, 59],
      ["监测点3", 1, 1, 0, 71],
      ["监测点2", 12, 31, 23, 62],
      ["监测点3", 12, 31, 23, 75],
      ["监测点4", 12, 31, 23, 62],
    ];
    examHead.forEach(function (item) {
      rows.push({
        监测点: item[0],
        月: item[1],
        日: item[2],
        时: item[3],
        湿度: item[4],
      });
    });

    const p3Abnormal = [1, 2, 5, 4, 3, 1, 1, 1, 2, 1, 1, 1, 1, 1, 3, 4, 3, 6, 1, 4, 3, 3, 3, 1, 4, 1, 1, 3, 4, 2];
    const otherAbnormal = {
      监测点1: [0, 1, 1, 0, 1, 0, 0, 1, 0, 1, 0, 0, 1, 0, 1, 0, 0, 1, 0, 1, 0, 0, 1, 0, 0, 1, 0, 1, 0, 0],
      监测点2: [1, 0, 1, 1, 0, 1, 0, 0, 1, 0, 1, 0, 1, 0, 0, 1, 1, 0, 1, 0, 0, 1, 0, 1, 0, 0, 1, 0, 1, 0],
      监测点4: [0, 0, 1, 0, 1, 0, 1, 0, 0, 1, 0, 0, 1, 0, 0, 1, 0, 1, 0, 0, 1, 0, 0, 1, 0, 1, 0, 0, 1, 0],
    };
    const hours = [2, 6, 10, 14, 18, 22];
    const points = ["监测点1", "监测点2", "监测点3", "监测点4"];

    points.forEach(function (point) {
      for (let day = 1; day <= 30; day += 1) {
        const abnormalCount =
          point === "监测点3" ? p3Abnormal[day - 1] : otherAbnormal[point][day - 1];
        for (let k = 0; k < 6; k += 1) {
          let humidity;
          if (k < abnormalCount) {
            humidity = k % 2 === 0 ? 54 + ((day + k) % 5) : 82 + ((day + k) % 6);
          } else {
            humidity = 62 + ((day * 3 + k * 5 + point.charCodeAt(3)) % 17);
          }
          rows.push({
            监测点: point,
            月: 6,
            日: day,
            时: hours[k],
            湿度: humidity,
          });
        }
      }
    });
    return rows;
  }

  function countBy(rows, key) {
    const map = {};
    rows.forEach(function (row) {
      const name = row[key];
      map[name] = (map[name] || 0) + 1;
    });
    return Object.keys(map)
      .sort()
      .map(function (name) {
        return { key: name, 监测点: name, 日: name, 湿度: map[name], count: map[name] };
      });
  }

  function isAbnormal(humidity) {
    return humidity < 60 || humidity > 80;
  }

  function traceQ2a() {
    const df = makeHumidityRows();
    const steps = [];
    const state = {
      df: df,
      df1: null,
      df2: null,
      df_g: null,
      df_sort: null,
      p: null,
      df3: null,
      df3_g: null,
      stage: "raw",
    };

    function snap(line, explain, stage) {
      state.stage = stage;
      steps.push({
        line: line,
        explain: explain,
        vars: {
          总记录数: df.length,
          df1行数: state.df1 ? state.df1.length : "—",
          df2行数: state.df2 ? state.df2.length : "—",
          p: state.p || "—",
          df3行数: state.df3 ? state.df3.length : "—",
        },
        viz: {
          type: "q2a",
          stage: stage,
          df: state.df,
          df1: state.df1,
          df2: state.df2,
          df_g: state.df_g,
          df_sort: state.df_sort,
          p: state.p,
          df3: state.df3,
          df3_g: state.df3_g,
        },
      });
    }

    snap(-1, "准备读取 humdata.xlsx。下表用按试卷结构生成的示例数据代替原文件。", "raw");
    snap(0, "导入 pandas，简称为 pd。", "raw");
    snap(1, "导入 matplotlib.pyplot，简称为 plt，后面用来画柱形图。", "raw");
    snap(2, "读入全部监测记录，共 " + df.length + " 行。列包括监测点、月、日、时、湿度。", "raw");
    state.df1 = df.filter(function (row) {
      return row.月 === 6;
    });
    snap(3, "筛选 6 月数据得到 df1，共 " + state.df1.length + " 行。", "june");
    state.df2 = state.df1.filter(function (row) {
      return isAbnormal(row.湿度);
    });
    snap(
      4,
      "从 df1 中筛出湿度 < 60 或 > 80 的异常记录，得到 df2，共 " + state.df2.length + " 行。",
      "abnormal"
    );
    snap(5, "注释说明：df2 就是 6 月湿度超出正常范围的数据。", "abnormal");
    state.df_g = countBy(state.df2, "监测点").map(function (item) {
      return { 监测点: item.监测点, 月: item.count, 日: item.count, 时: item.count, 湿度: item.count };
    });
    snap(
      6,
      "参考填空①：按监测点分组并计数。这里用 count()，所以“湿度”列实际保存的是异常次数。",
      "group"
    );
    state.df_sort = state.df_g.slice().sort(function (a, b) {
      return b.湿度 - a.湿度;
    });
    snap(7, "参考填空②：按“湿度”（异常次数）降序排序，异常最多的监测点排到第一行。", "sort");
    state.p = state.df_sort[0].监测点;
    snap(8, "把 df_sort 首行的监测点存入 p。当前 p = " + state.p + "。", "pick");
    state.df3 = state.df2.filter(function (row) {
      return row.监测点 === state.p;
    });
    snap(
      9,
      "参考填空③：从异常数据 df2 中取出监测点等于 p 的记录，得到 df3，共 " +
        state.df3.length +
        " 行。",
      "point"
    );
    const dayCount = {};
    for (let d = 1; d <= 30; d += 1) dayCount[d] = 0;
    state.df3.forEach(function (row) {
      dayCount[row.日] += 1;
    });
    state.df3_g = [];
    for (let d = 1; d <= 30; d += 1) {
      state.df3_g.push({ 日: d, 湿度: dayCount[d] });
    }
    snap(10, "按“日”分组计数，得到该监测点 6 月每天的异常次数。", "daily");
    snap(11, "用每天的异常次数绘制柱形图，对应试卷图 b。", "chart");
    snap(12, "设置绘图参数并显示柱形图。至此完成“找出异常最多的监测点并看它的日分布”。", "chart");
    return steps;
  }

  const DEFAULT_WINDOW_DATA = [
    72, 65, 70, 68, 75, 82, 66, 71, 69, 73, 77, 58, 70, 74, 76, 71, 68, 80, 79, 64, 61, 83,
  ];

  function parseNumberList(text) {
    const parts = String(text)
      .split(/[,\s，、]+/)
      .map(function (item) {
        return item.trim();
      })
      .filter(Boolean);
    if (parts.length < 5) {
      throw new Error("至少需要 5 个湿度值");
    }
    return parts.map(function (item) {
      const value = Number(item);
      if (!Number.isFinite(value)) {
        throw new Error("存在无法识别的数字：" + item);
      }
      return value;
    });
  }

  function inRange(value) {
    return value >= 60 && value <= 80;
  }

  function traceQ2b(data) {
    if (!Array.isArray(data) || data.length < 5) {
      throw new Error("至少需要 5 个湿度值");
    }
    const steps = [];
    const state = {
      data: data.slice(),
      max: null,
      count: null,
      sum: null,
      start: null,
      i: null,
      windowStart: null,
      output: "",
    };

    function snap(line, explain) {
      steps.push({
        line: line,
        explain: explain,
        vars: clone(state),
        viz: {
          type: "q2b",
          data: state.data.slice(),
          windowStart: state.windowStart,
          i: state.i,
          sum: state.sum,
          count: state.count,
          max: state.max,
          start: state.start,
        },
      });
    }

    snap(-1, "湿度序列已读入，共 " + data.length + " 个值。窗口长度固定为 5。");
    state.max = -1;
    snap(0, "max 记录目前找到的最大窗口湿度和，初值 -1 表示还没有合法窗口。");
    state.count = 0;
    state.sum = 0;
    snap(1, "count 记录当前窗口中超出 60～80 的个数，sum 记录窗口湿度和。");

    for (let i = 0; i < 5; i += 1) {
      state.i = i;
      state.windowStart = 0;
      snap(2, "初始化第一个窗口：处理下标 i = " + i + "。");
      state.sum += data[i];
      snap(3, "参考填空①：sum += data[i]，把 data[" + i + "] = " + data[i] + " 加入窗口和，sum = " + state.sum + "。");
      if (!inRange(data[i])) {
        snap(4, "data[" + i + "] = " + data[i] + " 不在 60～80 内，准备让 count 加 1。");
        state.count += 1;
        snap(5, "count += 1，当前窗口异常个数为 " + state.count + "。");
      } else {
        snap(4, "data[" + i + "] = " + data[i] + " 在正常范围内，count 不变。");
      }
    }

    if (state.count === 0) {
      snap(6, "第一个窗口全部合法，count == 0。");
      state.max = state.sum;
      snap(7, "max = sum = " + state.max + "。");
      state.start = 0;
      snap(8, "start = 0，记下第一个合法窗口的起始下标。");
    } else {
      snap(6, "第一个窗口 count = " + state.count + "，存在超标值，不能更新 max。");
    }
    state.i = 1;
    snap(9, "i = 1，接下来窗口起点从 1 开始向右滑动。");

    while (state.i <= data.length - 5) {
      state.windowStart = state.i;
      snap(
        10,
        "while 条件成立：i = " +
          state.i +
          "，窗口为 data[" +
          state.i +
          ".." +
          (state.i + 4) +
          "]。"
      );
      const leave = data[state.i - 1];
      state.sum -= leave;
      snap(11, "窗口右移，先减去离开的 data[" + (state.i - 1) + "] = " + leave + "，sum = " + state.sum + "。");
      if (!inRange(leave)) {
        snap(12, "离开的值 " + leave + " 原本是异常值，准备把 count 减 1。");
        state.count -= 1;
        snap(13, "count -= 1，当前异常个数为 " + state.count + "。");
      } else {
        snap(12, "离开的值 " + leave + " 原本合法，count 不变。");
      }
      const enterIndex = state.i + 4;
      const enter = data[enterIndex];
      state.sum += enter;
      snap(
        14,
        "参考填空②：sum += data[i+4]，加入新进入的 data[" +
          enterIndex +
          "] = " +
          enter +
          "，sum = " +
          state.sum +
          "。"
      );
      if (!inRange(enter)) {
        snap(15, "新进入的值 " + enter + " 不在正常范围，准备让 count 加 1。");
        state.count += 1;
        snap(16, "count += 1，当前异常个数为 " + state.count + "。");
      } else {
        snap(15, "新进入的值 " + enter + " 合法，count 不变。");
      }
      if (state.count === 0 && state.sum > state.max) {
        snap(
          17,
          "参考填空③成立：count == 0 且 sum > max。当前窗口合法，且湿度和更大。"
        );
        state.max = state.sum;
        snap(18, "max = sum = " + state.max + "。");
        state.start = state.i;
        snap(19, "start = i = " + state.start + "。若平均湿度相同，仍保留更早出现的窗口。");
      } else if (state.count !== 0) {
        snap(17, "当前窗口 count = " + state.count + "，不是全部合法，不更新答案。");
      } else {
        snap(
          17,
          "当前窗口合法，但 sum = " + state.sum + " 没有超过 max = " + state.max + "，保持原答案。"
        );
      }
      state.i += 1;
      snap(20, "i += 1，准备考察下一个窗口。");
    }

    state.windowStart = null;
    snap(10, "while 条件不成立：i = " + state.i + " 已经无法再取出长度为 5 的窗口。");
    if (state.max < 0) {
      state.output = "没有全部合法的窗口，原程序会在使用 start 时出错。";
      snap(21, "本题保证至少存在一个有效解。当前数据没有合法窗口，无法按原程序输出。");
    } else {
      state.output =
        "最高平均湿度值：" + state.max / 5 + "，起始下标：" + state.start;
      snap(21, "输出最高平均湿度值 " + state.max / 5 + "，起始下标 " + state.start + "。");
    }
    return steps;
  }

  const DEFAULT_Q3 = {
    n: 4,
    t: 50,
    records: [
      ["A1", 10],
      ["A2", 20],
      ["A1", 30],
      ["A3", 30],
      ["A1", 40],
    ],
  };

  function parseRecords(text) {
    const rows = String(text)
      .split(/\n+/)
      .map(function (line) {
        return line.trim();
      })
      .filter(Boolean)
      .map(function (line) {
        const parts = line.split(/[,\s，]+/).filter(Boolean);
        if (parts.length < 2) {
          throw new Error("记录格式应为：设备名,时刻");
        }
        const time = Number(parts[1]);
        if (!Number.isFinite(time)) {
          throw new Error("时刻必须是数字：" + line);
        }
        return [parts[0], time];
      });
    if (!rows.length) {
      throw new Error("至少需要一条开关机记录");
    }
    return rows;
  }

  function deviceIndex(name) {
    const match = String(name).match(/^A(\d+)$/i);
    if (!match) {
      throw new Error("设备名应为 A 加数字，例如 A0、A1");
    }
    return Number(match[1]);
  }

  function traceQ3(n, t, records) {
    n = Number(n);
    t = Number(t);
    if (!Number.isInteger(n) || n <= 0) {
      throw new Error("设备数量 n 必须是正整数");
    }
    if (!Number.isFinite(t) || t < 0) {
      throw new Error("时刻 t 必须是非负数字");
    }
    records.forEach(function (item) {
      const idx = deviceIndex(item[0]);
      if (idx < 0 || idx >= n) {
        throw new Error("设备 " + item[0] + " 超出 A0～A" + (n - 1));
      }
    });

    const steps = [];
    const state = {
      n: n,
      t: t,
      data: clone(records),
      ans: null,
      i: null,
      cname: null,
      num: null,
      sum: null,
      output: "",
      timeline: [],
    };

    function currentTimeline() {
      return state.timeline.map(function (item) {
        return clone(item);
      });
    }

    function snap(line, explain) {
      steps.push({
        line: line,
        explain: explain,
        vars: {
          n: state.n,
          t: state.t,
          i: state.i,
          cname: state.cname,
          num: state.num,
          ans: clone(state.ans),
          sum: state.sum,
          output: state.output,
        },
        viz: {
          type: "q3",
          n: n,
          t: t,
          data: clone(records),
          ans: clone(state.ans),
          i: state.i,
          num: state.num,
          sum: state.sum,
          timeline: currentTimeline(),
          eventIndex: line >= 3 && line <= 10 ? state.i : line > 10 ? records.length : -1,
        },
      });
    }

    snap(-1, "每天开始时所有设备关机。准备统计截止时刻 t = " + t + " 的开机总时长。");
    state.ans = [];
    snap(0, "ans 用来保存每台设备的 [累计开机时长, 最近一次开机时刻]。");

    for (let i = 0; i < n; i += 1) {
      state.i = i;
      snap(1, "准备为设备 A" + i + " 追加初始状态。");
      state.ans.push([0, -1]);
      state.timeline.push({ name: "A" + i, on: false, start: null, segments: [], total: 0 });
      snap(2, "ans.append([0, -1])：A" + i + " 累计时长 0，当前关机（用 -1 表示）。");
    }

    for (let i = 0; i < records.length; i += 1) {
      state.i = i;
      snap(3, "读取第 " + (i + 1) + " 条记录。");
      state.cname = records[i][0];
      snap(4, "cname = data[" + i + "][0] = " + state.cname + "。");
      state.num = deviceIndex(state.cname);
      snap(5, "参考填空①：num = int(cname[1:]) = " + state.num + "，对应 ans 中的下标。");
      const eventTime = records[i][1];
      if (state.ans[state.num][1] === -1) {
        snap(
          6,
          "ans[" + state.num + "][1] == -1，说明 " + state.cname + " 当前关机，这条记录表示开机。"
        );
        state.ans[state.num][1] = eventTime;
        state.timeline[state.num].on = true;
        state.timeline[state.num].start = eventTime;
        snap(7, "记下开机时刻 " + eventTime + "。");
      } else {
        snap(
          6,
          "ans[" + state.num + "][1] != -1，说明 " + state.cname + " 当前开机，这条记录表示关机。"
        );
        const start = state.ans[state.num][1];
        const delta = eventTime - start;
        snap(8, "进入 else 分支：这条记录表示关机。");
        state.ans[state.num][0] += delta;
        state.timeline[state.num].segments.push([start, eventTime]);
        state.timeline[state.num].total = state.ans[state.num][0];
        state.timeline[state.num].on = false;
        state.timeline[state.num].start = null;
        snap(
          9,
          "参考填空②：把本次开机时长 " +
            eventTime +
            " - " +
            start +
            " = " +
            delta +
            " 累加到 ans[" +
            state.num +
            "][0]。"
        );
        state.ans[state.num][1] = -1;
        snap(10, "关机后把最近开机时刻重新设为 -1。");
      }
    }

    state.sum = 0;
    snap(11, "sum = 0，开始汇总所有设备的开机时长。");
    for (let i = 0; i < n; i += 1) {
      state.i = i;
      snap(12, "检查设备 A" + i + " 在时刻 t 是否仍处于开机。");
      if (state.ans[i][1] !== -1) {
        snap(13, "参考填空③成立：A" + i + " 到 t 仍未关机。");
        const start = state.ans[i][1];
        state.ans[i][0] += t - start;
        state.timeline[i].segments.push([start, t]);
        state.timeline[i].total = state.ans[i][0];
        state.timeline[i].on = false;
        state.timeline[i].start = null;
        snap(14, "补上最后一段开机时长 " + t + " - " + start + " = " + (t - start) + "。");
      } else {
        snap(13, "A" + i + " 在 t 时刻已经关机，不必再补时长。");
      }
      state.sum += state.ans[i][0];
      snap(15, "sum += ans[" + i + "][0]，当前总时长为 " + state.sum + "。");
    }
    state.output = "开机总时长： " + state.sum;
    snap(16, "输出开机总时长 " + state.sum + "。试卷示例数据的结果应为 80。");
    return steps;
  }

  const api = {
    uniqueDigits: uniqueDigits,
    q1Options: q1Options,
    traceQ1: traceQ1,
    makeHumidityRows: makeHumidityRows,
    traceQ2a: traceQ2a,
    DEFAULT_WINDOW_DATA: DEFAULT_WINDOW_DATA,
    parseNumberList: parseNumberList,
    traceQ2b: traceQ2b,
    DEFAULT_Q3: DEFAULT_Q3,
    parseRecords: parseRecords,
    traceQ3: traceQ3,
    isAbnormal: isAbnormal,
  };

  if (typeof module !== "undefined" && module.exports) {
    module.exports = api;
  }
  root.ExamSim = api;
})(typeof window !== "undefined" ? window : globalThis);
