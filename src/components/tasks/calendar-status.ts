export type CalendarStatus = "PENDING" | "COMPLETED" | "IGNORED" | "PROJECTED";
export type StatusFilter = "ALL" | "FINISHED" | "COMPLETED" | "IGNORED" | "PENDING";

export function matchesCalendarFilter(status: CalendarStatus, filter: StatusFilter) {
  if (filter === "ALL") return true;
  if (filter === "FINISHED") return status === "COMPLETED" || status === "IGNORED";
  if (filter === "PENDING") return status === "PENDING" || status === "PROJECTED";
  return status === filter;
}
