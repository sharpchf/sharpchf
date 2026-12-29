const assert = require("assert");
const sim = require("../js/simulators.js");

function last(steps) {
  return steps[steps.length - 1];
}

assert.strictEqual(sim.uniqueDigits(975357), 4);
assert.strictEqual(sim.uniqueDigits(876985), 5);
assert.strictEqual(sim.uniqueDigits(808890), 3);
assert.strictEqual(sim.uniqueDigits(4326479), 6);

const q1 = sim.traceQ1(876985);
assert.strictEqual(last(q1).vars.output, "5");
assert.strictEqual(last(q1).vars.c, 5);

const q1b = sim.traceQ1(808890);
assert.strictEqual(last(q1b).vars.c, 3);

const q2a = sim.traceQ2a();
const chart = last(q2a).viz;
assert.strictEqual(chart.p, "监测点3");
assert.ok(chart.df3_g.length === 30);
assert.ok(chart.df2.length > 0);

const q2b = sim.traceQ2b(sim.DEFAULT_WINDOW_DATA);
const q2bLast = last(q2b);
assert.ok(q2bLast.vars.max > 0);
assert.ok(q2bLast.vars.start >= 0);
const window = sim.DEFAULT_WINDOW_DATA.slice(q2bLast.vars.start, q2bLast.vars.start + 5);
assert.ok(window.every(function (v) { return v >= 60 && v <= 80; }));
assert.strictEqual(q2bLast.vars.max / 5, window.reduce(function (a, b) { return a + b; }, 0) / 5);

const q3 = sim.traceQ3(sim.DEFAULT_Q3.n, sim.DEFAULT_Q3.t, sim.DEFAULT_Q3.records);
assert.strictEqual(last(q3).vars.sum, 80);
assert.strictEqual(last(q3).vars.output, "开机总时长： 80");

console.log("all simulator tests passed");
console.log("q1 steps", q1.length, "q2a", q2a.length, "q2b", q2b.length, "q3", q3.length);
console.log("q2b result", q2bLast.vars.output);
console.log("q2a p", chart.p, "abnormal", chart.df2.length);
