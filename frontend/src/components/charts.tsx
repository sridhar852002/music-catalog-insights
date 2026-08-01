"use client";

import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  Line,
  LineChart,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from "recharts";
import { useState, type ReactNode } from "react";
import type {
  GrowthPoint,
  HistogramBucket,
  LabelledCount,
  YearCount,
} from "@/lib/types";

/*
 * Shared chart chrome.
 *
 * Grid and axes are solid hairlines one shade off the surface, deliberately
 * recessive; marks are thin, with 4px rounded ends anchored to the baseline.
 * Every chart ships a hover tooltip, and every chart card offers a table view so
 * the numbers are reachable without relying on colour or hover.
 *
 * Entrance animation is switched off on every series. A dashboard is read, not
 * watched, so the growing-bar effect buys nothing - and Recharts' pie animation
 * was observed to stall at frame zero here, leaving the donut permanently
 * invisible. Rendering the final geometry immediately removes that whole class
 * of failure and makes the first paint deterministic.
 */

const AXIS_STYLE = { fontSize: 11, fill: "var(--chart-axis)" } as const;
const GRID_PROPS = {
  stroke: "var(--chart-grid)",
  strokeWidth: 1,
  vertical: false,
} as const;

/** Rounded top for vertical bars / right end for horizontal bars. */
const BAR_RADIUS_VERTICAL: [number, number, number, number] = [4, 4, 0, 0];
const BAR_RADIUS_HORIZONTAL: [number, number, number, number] = [0, 4, 4, 0];

interface TooltipEntry {
  name?: string;
  value?: number | string;
  payload?: Record<string, unknown>;
}

function ChartTooltip({
  active,
  payload,
  label,
  valueLabel,
}: {
  active?: boolean;
  payload?: TooltipEntry[];
  label?: string | number;
  valueLabel: string;
}) {
  if (!active || !payload || payload.length === 0) return null;
  const entry = payload[0];

  return (
    <div
      className="rounded-lg border px-3 py-2 text-xs shadow-md"
      style={{
        background: "var(--chart-tooltip-bg)",
        borderColor: "var(--chart-tooltip-border)",
      }}
    >
      <p className="font-medium text-slate-900 dark:text-slate-100">{label}</p>
      <p className="mt-0.5 text-slate-600 dark:text-slate-400">
        {entry.value} {valueLabel}
      </p>
    </div>
  );
}

/**
 * Card wrapper with a chart/table toggle.
 *
 * The table view is not decoration: three light-mode palette slots sit below 3:1
 * contrast against the surface, and the relief rule for that is visible labels or
 * a table. It also makes every chart readable without colour vision.
 */
export function ChartCard({
  title,
  subtitle,
  children,
  table,
}: {
  title: string;
  subtitle?: string;
  children: ReactNode;
  table: { columns: [string, string]; rows: [string, number][] };
}) {
  const [view, setView] = useState<"chart" | "table">("chart");

  return (
    <div className="viz-root rounded-xl border border-slate-200 bg-white p-5 dark:border-slate-800 dark:bg-slate-900">
      <div className="mb-4 flex items-start justify-between gap-3">
        <div>
          <h3 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
            {title}
          </h3>
          {subtitle ? (
            <p className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">{subtitle}</p>
          ) : null}
        </div>

        <button
          type="button"
          onClick={() => setView((v) => (v === "chart" ? "table" : "chart"))}
          className="shrink-0 rounded-md border border-slate-300 px-2 py-1 text-xs font-medium text-slate-600 transition hover:bg-slate-50 dark:border-slate-700 dark:text-slate-400 dark:hover:bg-slate-800"
        >
          {view === "chart" ? "Table" : "Chart"}
        </button>
      </div>

      {view === "chart" ? (
        children
      ) : (
        <div className="max-h-72 overflow-auto">
          <table className="w-full text-left text-sm">
            <thead className="sticky top-0 bg-white dark:bg-slate-900">
              <tr className="border-b border-slate-200 dark:border-slate-800">
                <th className="py-2 pr-3 font-medium text-slate-600 dark:text-slate-400">
                  {table.columns[0]}
                </th>
                <th className="py-2 text-right font-medium text-slate-600 dark:text-slate-400">
                  {table.columns[1]}
                </th>
              </tr>
            </thead>
            <tbody>
              {table.rows.map(([key, value]) => (
                <tr key={key} className="border-b border-slate-100 dark:border-slate-800/60">
                  <td className="py-1.5 pr-3">{key}</td>
                  <td className="py-1.5 text-right tabular-nums">{value}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}

/** Part-to-whole. Capped at six segments; the tail folds into "Other". */
export function GenreDonut({ data }: { data: LabelledCount[] }) {
  const MAX_SEGMENTS = 6;

  const sorted = [...data].sort((a, b) => b.count - a.count);
  const head = sorted.slice(0, MAX_SEGMENTS - 1);
  const tail = sorted.slice(MAX_SEGMENTS - 1);

  const segments =
    tail.length > 0
      ? [
          ...head,
          { label: "Other", count: tail.reduce((sum, g) => sum + g.count, 0) },
        ]
      : head;

  const total = segments.reduce((sum, s) => sum + s.count, 0);
  const colors = [
    "var(--chart-1)",
    "var(--chart-2)",
    "var(--chart-3)",
    "var(--chart-4)",
    "var(--chart-5)",
    "var(--chart-6)",
  ];

  return (
    <div className="flex flex-col gap-4 sm:flex-row sm:items-center">
      <div className="h-52 w-full sm:w-1/2">
        <ResponsiveContainer width="100%" height="100%">
          <PieChart>
            <Pie
              data={segments}
              dataKey="count"
              nameKey="label"
              innerRadius="58%"
              outerRadius="86%"
              paddingAngle={2}
              // A 2px surface gap separates segments instead of a border.
              stroke="var(--chart-surface)"
              strokeWidth={2}
              isAnimationActive={false}
            >
              {segments.map((segment, index) => (
                <Cell key={segment.label} fill={colors[index % colors.length]} />
              ))}
            </Pie>
            <Tooltip content={<ChartTooltip valueLabel="albums" />} />
          </PieChart>
        </ResponsiveContainer>
      </div>

      {/*
        Always-visible legend carrying label + count + share. This is the relief
        for the low-contrast light-mode slots, and it means identity is never
        communicated by colour alone.
      */}
      <ul className="w-full space-y-1.5 sm:w-1/2">
        {segments.map((segment, index) => (
          <li key={segment.label} className="flex items-center gap-2 text-sm">
            <span
              className="h-2.5 w-2.5 shrink-0 rounded-sm"
              style={{ background: colors[index % colors.length] }}
              aria-hidden="true"
            />
            <span className="flex-1 truncate text-slate-700 dark:text-slate-300">
              {segment.label}
            </span>
            <span className="tabular-nums text-slate-500 dark:text-slate-400">
              {segment.count}
            </span>
            <span className="w-10 text-right tabular-nums text-xs text-slate-400">
              {total > 0 ? Math.round((segment.count / total) * 100) : 0}%
            </span>
          </li>
        ))}
      </ul>
    </div>
  );
}

/** Horizontal bar: category labels are long, so they belong on the y-axis. */
export function TopArtistsBar({ data }: { data: LabelledCount[] }) {
  return (
    <div style={{ height: Math.max(200, data.length * 32 + 24) }}>
      <ResponsiveContainer width="100%" height="100%">
        <BarChart data={data} layout="vertical" margin={{ left: 4, right: 24 }}>
          <CartesianGrid {...GRID_PROPS} horizontal={false} vertical />
          <XAxis type="number" allowDecimals={false} tick={AXIS_STYLE} axisLine={false} tickLine={false} />
          <YAxis
            type="category"
            dataKey="label"
            width={120}
            tick={AXIS_STYLE}
            axisLine={false}
            tickLine={false}
          />
          <Tooltip
            cursor={{ fill: "var(--chart-grid)", fillOpacity: 0.4 }}
            content={<ChartTooltip valueLabel="albums" />}
          />
          {/* One series, one colour - the bar length already encodes magnitude. */}
          <Bar
            dataKey="count"
            fill="var(--chart-1)"
            radius={BAR_RADIUS_HORIZONTAL}
            barSize={14}
            isAnimationActive={false}
          />
        </BarChart>
      </ResponsiveContainer>
    </div>
  );
}

export function ReleasesByYearBar({ data }: { data: YearCount[] }) {
  return (
    <div className="h-56">
      <ResponsiveContainer width="100%" height="100%">
        <BarChart data={data} margin={{ left: -16, right: 8, top: 4 }}>
          <CartesianGrid {...GRID_PROPS} />
          <XAxis dataKey="year" tick={AXIS_STYLE} axisLine={false} tickLine={false} minTickGap={12} />
          <YAxis allowDecimals={false} tick={AXIS_STYLE} axisLine={false} tickLine={false} />
          <Tooltip
            cursor={{ fill: "var(--chart-grid)", fillOpacity: 0.4 }}
            content={<ChartTooltip valueLabel="albums released" />}
          />
          <Bar
            dataKey="count"
            fill="var(--chart-1)"
            radius={BAR_RADIUS_VERTICAL}
            maxBarSize={26}
            isAnimationActive={false}
          />
        </BarChart>
      </ResponsiveContainer>
    </div>
  );
}

export function TrackHistogram({ data }: { data: HistogramBucket[] }) {
  return (
    <div className="h-56">
      <ResponsiveContainer width="100%" height="100%">
        <BarChart data={data} margin={{ left: -16, right: 8, top: 4 }}>
          <CartesianGrid {...GRID_PROPS} />
          <XAxis dataKey="label" tick={AXIS_STYLE} axisLine={false} tickLine={false} />
          <YAxis allowDecimals={false} tick={AXIS_STYLE} axisLine={false} tickLine={false} />
          <Tooltip
            cursor={{ fill: "var(--chart-grid)", fillOpacity: 0.4 }}
            content={<ChartTooltip valueLabel="albums" />}
          />
          {/* Histogram bins are contiguous, so bars sit close with a 2px gap. */}
          <Bar
            dataKey="count"
            fill="var(--chart-1)"
            radius={BAR_RADIUS_VERTICAL}
            barSize={44}
            isAnimationActive={false}
          />
        </BarChart>
      </ResponsiveContainer>
    </div>
  );
}

export function GrowthLine({ data }: { data: GrowthPoint[] }) {
  /*
   * A line needs at least two points to mean anything. A library built entirely
   * within one month would otherwise render as a single floating dot, which reads
   * as a broken chart rather than as "no trend yet".
   */
  if (data.length < 2) {
    const only = data[0];
    return (
      <div className="flex h-56 flex-col items-center justify-center rounded-lg border border-dashed border-slate-300 px-6 text-center dark:border-slate-700">
        <p className="text-2xl font-bold tabular-nums">{only ? only.cumulative : 0}</p>
        <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
          {only
            ? `albums, all added in ${only.month}`
            : "No albums saved yet"}
        </p>
        <p className="mt-2 max-w-xs text-xs text-slate-400">
          The growth trend appears once your library spans more than one month.
        </p>
      </div>
    );
  }

  return (
    <div className="h-56">
      <ResponsiveContainer width="100%" height="100%">
        <LineChart data={data} margin={{ left: -16, right: 12, top: 8 }}>
          <CartesianGrid {...GRID_PROPS} />
          <XAxis dataKey="month" tick={AXIS_STYLE} axisLine={false} tickLine={false} minTickGap={16} />
          <YAxis allowDecimals={false} tick={AXIS_STYLE} axisLine={false} tickLine={false} />
          <Tooltip content={<ChartTooltip valueLabel="albums in library" />} />
          <Line
            type="monotone"
            dataKey="cumulative"
            stroke="var(--chart-1)"
            strokeWidth={2}
            dot={{ r: 3, strokeWidth: 0, fill: "var(--chart-1)" }}
            activeDot={{ r: 5, strokeWidth: 2, stroke: "var(--chart-surface)" }}
            isAnimationActive={false}
          />
        </LineChart>
      </ResponsiveContainer>
    </div>
  );
}

export function RatingBar({ data }: { data: LabelledCount[] }) {
  return (
    <div className="h-56">
      <ResponsiveContainer width="100%" height="100%">
        <BarChart data={data} margin={{ left: -16, right: 8, top: 4 }}>
          <CartesianGrid {...GRID_PROPS} />
          <XAxis dataKey="label" tick={AXIS_STYLE} axisLine={false} tickLine={false} />
          <YAxis allowDecimals={false} tick={AXIS_STYLE} axisLine={false} tickLine={false} />
          <Tooltip
            cursor={{ fill: "var(--chart-grid)", fillOpacity: 0.4 }}
            content={<ChartTooltip valueLabel="albums" />}
          />
          <Bar
            dataKey="count"
            fill="var(--chart-1)"
            radius={BAR_RADIUS_VERTICAL}
            barSize={40}
            isAnimationActive={false}
          />
        </BarChart>
      </ResponsiveContainer>
    </div>
  );
}
