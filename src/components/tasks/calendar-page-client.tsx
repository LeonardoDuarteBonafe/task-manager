"use client";

import { useEffect, useMemo, useState } from "react";
import { useSession } from "next-auth/react";
import { AppShell } from "@/components/ui/app-shell";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import { OfflineRouteLink } from "@/components/ui/offline-route-link";
import { apiRequest } from "@/lib/http-client";
import { isForcedUser } from "@/lib/mock-mode";
import { createMockDataset } from "@/lib/mocks/task-data";
import { applyOccurrenceActionOffline, getOfflineRuntimeSnapshot, loadOccurrencePageFromCache, syncOccurrenceDetailsFromServer } from "@/lib/offline/offline-store";
import { OFFLINE_RUNTIME_EVENT } from "@/lib/offline/events";
import { readOfflineLastUser } from "@/lib/offline/user-session";
import { cn } from "@/lib/utils";
import { buildOccurrenceSchedule } from "@/server/services/task-domain/recurrence";
import { OccurrenceDialog } from "./occurrence-dialog";
import { matchesCalendarFilter, type CalendarStatus, type StatusFilter } from "./calendar-status";
import type { OccurrenceDetailsDto, OccurrenceDto } from "./types";

type CalendarItem = {
  id: string;
  taskId: string;
  taskCode: number;
  title: string;
  scheduledAt: string;
  status: CalendarStatus;
};

const filters: { value: StatusFilter; label: string }[] = [
  { value: "ALL", label: "Todas" },
  { value: "FINISHED", label: "Finalizadas" },
  { value: "COMPLETED", label: "Concluídas" },
  { value: "IGNORED", label: "Ignoradas" },
  { value: "PENDING", label: "Pendentes" },
];

function statusClass(item: CalendarItem) {
  if (item.status === "COMPLETED") return "bg-emerald-100 text-emerald-800 dark:bg-emerald-500/15 dark:text-emerald-200";
  if (item.status === "IGNORED") return "bg-slate-200 text-slate-700 dark:bg-slate-500/20 dark:text-slate-200";
  if (item.status === "PROJECTED") return "bg-blue-100 text-blue-800 dark:bg-blue-500/15 dark:text-blue-200";
  if (new Date(item.scheduledAt).getTime() < Date.now()) return "bg-rose-100 text-rose-800 dark:bg-rose-500/15 dark:text-rose-200";
  return "bg-amber-100 text-amber-800 dark:bg-amber-500/15 dark:text-amber-200";
}

const weekdays = ["Dom", "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb"];
const keyForDate = (date: Date) => `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, "0")}-${String(date.getDate()).padStart(2, "0")}`;
const toCalendarItem = (item: OccurrenceDto): CalendarItem => ({
  id: item.id, taskId: item.taskId, taskCode: item.task.taskCode, title: item.task.title, scheduledAt: item.scheduledAt, status: item.status,
});

function statusLabel(item: CalendarItem) {
  if (item.status === "COMPLETED") return "Concluída";
  if (item.status === "IGNORED") return "Ignorada";
  if (item.status === "PROJECTED") return "Prevista";
  return new Date(item.scheduledAt).getTime() < Date.now() ? "Atrasada" : "Pendente";
}

export function CalendarPageClient() {
  const { data: session, status } = useSession();
  const [offlineUserId, setOfflineUserId] = useState<string | null>(null);
  const userId = session?.user?.id ?? offlineUserId;
  const mockMode = isForcedUser(session?.user);
  const [month, setMonth] = useState(() => new Date(new Date().getFullYear(), new Date().getMonth(), 1));
  const [selected, setSelected] = useState(() => keyForDate(new Date()));
  const [items, setItems] = useState<CalendarItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [offline, setOffline] = useState(false);
  const [refresh, setRefresh] = useState(0);
  const [filter, setFilter] = useState<StatusFilter>("ALL");
  const [selectedOccurrenceId, setSelectedOccurrenceId] = useState<string | null>(null);
  const [actionLoadingId, setActionLoadingId] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [mockDataset] = useState(() => createMockDataset());
  const [mockOccurrences, setMockOccurrences] = useState<OccurrenceDetailsDto[]>(() => mockDataset.occurrences);

  useEffect(() => { setOfflineUserId(readOfflineLastUser()?.id ?? null); }, []);
  useEffect(() => {
    const reload = () => setRefresh((value) => value + 1);
    let lastSyncAt = getOfflineRuntimeSnapshot().lastSyncAt;
    const refreshAfterSync = () => {
      const nextSyncAt = getOfflineRuntimeSnapshot().lastSyncAt;
      if (nextSyncAt && nextSyncAt !== lastSyncAt) {
        lastSyncAt = nextSyncAt;
        reload();
      }
    };
    window.addEventListener("online", reload);
    window.addEventListener("offline", reload);
    window.addEventListener("focus", reload);
    window.addEventListener(OFFLINE_RUNTIME_EVENT, refreshAfterSync);
    return () => { window.removeEventListener("online", reload); window.removeEventListener("offline", reload); window.removeEventListener("focus", reload); window.removeEventListener(OFFLINE_RUNTIME_EVENT, refreshAfterSync); };
  }, []);

  useEffect(() => {
    if (!userId) {
      if (status !== "loading") setLoading(false);
      return;
    }
    let cancelled = false;
    const from = new Date(month.getFullYear(), month.getMonth(), 1);
    const until = new Date(month.getFullYear(), month.getMonth() + 1, 1);
    async function load() {
      setLoading(true);
      setError(null);
      try {
        let result: CalendarItem[];
        let cached = false;
        if (mockMode) {
          result = mockOccurrences.map(toCalendarItem);
          const existing = new Set(result.map((item) => `${item.taskId}:${new Date(item.scheduledAt).toISOString()}`));
          const now = new Date();
          for (const task of mockDataset.tasks.filter((item) => item.status === "ACTIVE")) {
            const start = new Date(Math.max(from.getTime(), now.getTime()));
            const schedule = buildOccurrenceSchedule({ ...task, startDate: new Date(task.startDate), endDate: task.endDate ? new Date(task.endDate) : null }, start, new Date(until.getTime() - 1));
            for (const date of schedule) {
              const key = `${task.id}:${date.toISOString()}`;
              if (!existing.has(key)) result.push({ id: key, taskId: task.id, taskCode: task.taskCode, title: task.title, scheduledAt: date.toISOString(), status: "PROJECTED" });
            }
          }
        } else if (navigator.onLine) {
          const query = new URLSearchParams({ from: from.toISOString(), until: until.toISOString() });
          result = await apiRequest<CalendarItem[]>(`/api/calendario?${query}`);
        } else {
          cached = true;
          const all: OccurrenceDto[] = [];
          let page = 1;
          let pages = 1;
          do {
            const data = await loadOccurrencePageFromCache(userId!, page, {});
            all.push(...data.items);
            pages = data.totalPages;
            page += 1;
          } while (page <= pages);
          result = all.map(toCalendarItem);
        }
        if (!cancelled) {
          setItems(result.filter((item) => new Date(item.scheduledAt) >= from && new Date(item.scheduledAt) < until));
          setOffline(cached);
        }
      } catch (err) {
        if (!cancelled) { setItems([]); setError(err instanceof Error ? err.message : "Não foi possível carregar o calendário."); }
      } finally {
        if (!cancelled) setLoading(false);
      }
    }
    void load();
    return () => { cancelled = true; };
  }, [month, userId, mockMode, status, refresh, mockDataset, mockOccurrences]);

  const grouped = useMemo(() => {
    const groups = new Map<string, CalendarItem[]>();
    for (const item of items) {
      const key = keyForDate(new Date(item.scheduledAt));
      groups.set(key, [...(groups.get(key) ?? []), item]);
    }
    for (const group of groups.values()) group.sort((a, b) => a.scheduledAt.localeCompare(b.scheduledAt));
    return groups;
  }, [items]);
  const days = new Date(month.getFullYear(), month.getMonth() + 1, 0).getDate();
  const dayItems = grouped.get(selected) ?? [];
  const selectedItems = dayItems.filter((item) => matchesCalendarFilter(item.status, filter));
  const summary = {
    finished: dayItems.filter((item) => matchesCalendarFilter(item.status, "FINISHED")).length,
    completed: dayItems.filter((item) => item.status === "COMPLETED").length,
    ignored: dayItems.filter((item) => item.status === "IGNORED").length,
    pending: dayItems.filter((item) => matchesCalendarFilter(item.status, "PENDING")).length,
  };
  const selectedDate = new Date(`${selected}T12:00:00`);
  const monthLabel = new Intl.DateTimeFormat("pt-BR", { month: "long", year: "numeric" }).format(month);
  const today = keyForDate(new Date());

  function changeMonth(offset: number) {
    const next = new Date(month.getFullYear(), month.getMonth() + offset, 1);
    setMonth(next);
    setSelected(keyForDate(next));
  }
  function goToday() {
    const date = new Date();
    setMonth(new Date(date.getFullYear(), date.getMonth(), 1));
    setSelected(keyForDate(date));
  }

  async function handleOccurrenceAction(id: string, action: "complete" | "ignore") {
    if (!userId) return;
    setActionLoadingId(id);
    setActionError(null);
    const nextStatus = action === "complete" ? "COMPLETED" : "IGNORED";
    try {
      if (mockMode) {
        const now = new Date().toISOString();
        setMockOccurrences((current) => current.map((item) => item.id === id ? {
          ...item,
          status: nextStatus,
          isEnded: true,
          treatedAt: now,
          completedAt: action === "complete" ? now : item.completedAt,
          ignoredAt: action === "ignore" ? now : item.ignoredAt,
          history: [{ id: `mock-${Date.now()}`, action: nextStatus, actedAt: now }, ...item.history],
        } : item));
      } else if (navigator.onLine) {
        await apiRequest(`/api/occurrences/${encodeURIComponent(id)}/${action}`, { method: "POST", body: JSON.stringify({ userId }) });
        // Keep the offline copy in step with the successful server action.
        await syncOccurrenceDetailsFromServer(id, userId).catch(() => null);
      } else {
        await applyOccurrenceActionOffline(id, userId, action);
      }
      setItems((current) => current.map((item) => item.id === id ? { ...item, status: nextStatus } : item));
    } catch (err) {
      setActionError(err instanceof Error ? err.message : "Não foi possível atualizar a tarefa.");
      throw err;
    } finally {
      setActionLoadingId(null);
    }
  }

  return (
    <AppShell title="Calendário" subtitle="Veja suas tarefas organizadas por dia." showPageHeader={false}>
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div><p className="text-xs font-semibold uppercase tracking-[0.25em] text-[var(--muted-strong)]">Sua agenda</p><h1 className="mt-2 font-display text-4xl text-[var(--foreground)]">Calendário</h1><p className="mt-2 text-sm text-[var(--muted)]">Acompanhe suas tarefas e o andamento de cada dia.</p></div>
        <Button onClick={goToday} type="button" variant="secondary">Hoje</Button>
      </div>
      <div aria-label="Filtrar tarefas por situação" className="flex flex-wrap gap-2" role="group">
        {filters.map((option) => (
          <button key={option.value} type="button" aria-pressed={filter === option.value} onClick={() => setFilter(option.value)} className={cn("min-h-10 rounded-full border px-4 py-2 text-sm font-semibold transition focus:outline-none focus:ring-2 focus:ring-[var(--ring)]", filter === option.value ? "border-transparent bg-[var(--surface-accent)] text-white" : "border-[var(--border-subtle)] bg-[var(--surface-card)] text-[var(--foreground)] hover:border-[var(--border-strong)]")}>
            {option.label}
          </button>
        ))}
      </div>
      <div className="grid items-start gap-5 lg:grid-cols-[minmax(0,1.25fr)_minmax(300px,0.75fr)]">
        <Card>
          <div className="mb-5 flex items-center justify-between gap-3">
            <Button aria-label="Mês anterior" onClick={() => changeMonth(-1)} type="button" variant="secondary">‹</Button>
            <h2 aria-live="polite" className="text-center text-lg font-semibold capitalize text-[var(--foreground)]">{monthLabel}</h2>
            <Button aria-label="Próximo mês" onClick={() => changeMonth(1)} type="button" variant="secondary">›</Button>
          </div>
          <div className="grid grid-cols-7 gap-1 text-center sm:gap-2">
            {weekdays.map((day) => <div key={day} className="pb-2 text-xs font-semibold text-[var(--muted)]">{day}</div>)}
            {Array.from({ length: month.getDay() }, (_, index) => <div key={`empty-${index}`} />)}
            {Array.from({ length: days }, (_, index) => {
              const date = new Date(month.getFullYear(), month.getMonth(), index + 1);
              const key = keyForDate(date);
              const count = (grouped.get(key) ?? []).filter((item) => matchesCalendarFilter(item.status, filter)).length;
              return <button key={key} type="button" aria-label={`${date.toLocaleDateString("pt-BR")}, ${count} ${count === 1 ? "tarefa" : "tarefas"} no filtro ${filters.find((option) => option.value === filter)?.label}`} aria-pressed={selected === key} onClick={() => setSelected(key)} className={cn("flex min-h-14 flex-col items-center justify-center gap-1 rounded-xl border text-sm transition focus:outline-none focus:ring-2 focus:ring-[var(--ring)] sm:min-h-20", selected === key ? "border-transparent bg-[var(--surface-accent)] text-white" : "border-transparent text-[var(--foreground)] hover:border-[var(--border-subtle)] hover:bg-[var(--surface-elevated)]", today === key && selected !== key && "border-[var(--surface-accent)]")}><span className="font-semibold">{index + 1}</span>{count > 0 ? <span className={cn("text-[0.65rem]", selected === key ? "text-white" : "text-[var(--muted-strong)]")}>{count} {count === 1 ? "tarefa" : "tarefas"}</span> : <span className="h-4" />}</button>;
            })}
          </div>
        </Card>
        <Card>
          <p className="text-xs font-semibold uppercase tracking-[0.2em] text-[var(--muted-strong)]">Agenda do dia</p>
          <h2 className="mt-2 text-xl font-semibold capitalize text-[var(--foreground)]">{selectedDate.toLocaleDateString("pt-BR", { weekday: "long", day: "numeric", month: "long" })}</h2>
          {offline ? <p className="mt-3 text-sm text-[var(--muted)]">Sem conexão: mostrando as ocorrências salvas neste dispositivo.</p> : null}
          {loading ? <p className="mt-6 text-sm text-[var(--muted)]" role="status">Carregando tarefas...</p> : null}
          {!loading && error ? <p className="mt-6 text-sm text-red-600" role="alert">{error}</p> : null}
          {!loading && !error && !userId ? <p className="mt-6 text-sm text-[var(--muted)]">Entre na sua conta para ver suas tarefas.</p> : null}
          {!loading && !error && userId ? (
            <>
              <div aria-label="Resumo do dia" className="mt-5 grid grid-cols-2 gap-2 sm:grid-cols-4 lg:grid-cols-2 xl:grid-cols-4">
                {[
                  { label: "Finalizadas", count: summary.finished },
                  { label: "Concluídas", count: summary.completed },
                  { label: "Ignoradas", count: summary.ignored },
                  { label: "Pendentes", count: summary.pending },
                ].map((stat) => <div key={stat.label} className="rounded-2xl border border-[var(--border-subtle)] bg-[var(--surface-elevated)] px-3 py-3"><p className="text-xl font-semibold text-[var(--foreground)]">{stat.count}</p><p className="mt-1 text-xs text-[var(--muted-strong)]">{stat.label}</p></div>)}
              </div>
              <p className="mt-3 text-xs leading-5 text-[var(--muted)]">Finalizadas incluem concluídas e ignoradas. Pendentes incluem tarefas previstas.</p>
              {selectedItems.length === 0 ? <p className="mt-6 text-sm text-[var(--muted)]">{dayItems.length === 0 ? "Nenhuma tarefa para este dia." : "Nenhuma tarefa neste dia corresponde ao filtro selecionado."}</p> : null}
              {selectedItems.length > 0 ? <ul className="mt-5 space-y-3">{selectedItems.map((item) => (
                <li key={item.id} className="rounded-2xl border border-[var(--border-subtle)] bg-[var(--surface-elevated)] p-4">
                  <div className="flex items-start justify-between gap-3">
                    <div className="min-w-0"><p className="text-xs font-semibold text-[var(--muted-strong)]">{new Date(item.scheduledAt).toLocaleTimeString("pt-BR", { hour: "2-digit", minute: "2-digit" })} · Tarefa #{item.taskCode}</p><p className="mt-1 break-words font-semibold text-[var(--foreground)]">{item.title}</p></div>
                    <span className={cn("shrink-0 rounded-full px-2.5 py-1 text-xs font-semibold", statusClass(item))}>{statusLabel(item)}</span>
                  </div>
                  <div className="mt-3 flex flex-wrap items-center gap-3">
                    {item.status !== "PROJECTED" ? <Button className="min-h-10" onClick={() => { setActionError(null); setSelectedOccurrenceId(item.id); }} type="button" variant="secondary">Ver detalhes e gerenciar</Button> : null}
                    <OfflineRouteLink href={`/tasks?code=${item.taskCode}&page=1`} className="inline-flex min-h-10 items-center text-sm font-semibold text-[var(--foreground)] underline underline-offset-4">Ver tarefa</OfflineRouteLink>
                  </div>
                </li>
              ))}</ul> : null}
            </>
          ) : null}
          {!loading && selectedItems.some((item) => item.status === "PROJECTED") ? <p className="mt-4 text-xs leading-5 text-[var(--muted)]">Tarefas previstas seguem a programação atual e podem mudar se a tarefa for editada ou encerrada.</p> : null}
        </Card>
      </div>
      <OccurrenceDialog
        actionError={actionError}
        initialOccurrence={mockOccurrences.find((item) => item.id === selectedOccurrenceId) ?? null}
        isMockMode={mockMode}
        loadingActionId={actionLoadingId}
        occurrenceId={selectedOccurrenceId}
        onClose={() => { setSelectedOccurrenceId(null); setActionError(null); }}
        onComplete={(id) => handleOccurrenceAction(id, "complete")}
        onIgnore={(id) => handleOccurrenceAction(id, "ignore")}
        open={Boolean(selectedOccurrenceId)}
        userId={userId ?? ""}
      />
    </AppShell>
  );
}
