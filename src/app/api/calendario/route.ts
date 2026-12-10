import { z } from "zod";
import { prisma } from "@/lib/prisma";
import { buildOccurrenceSchedule } from "@/server/services/task-domain/recurrence";
import { ApiRouteError, handleApiError, ok, requireAuthenticatedUserId } from "../_shared/http";

const querySchema = z.object({ from: z.coerce.date(), until: z.coerce.date() });

export async function GET(request: Request) {
  try {
    const userId = await requireAuthenticatedUserId();
    const params = new URL(request.url).searchParams;
    const { from, until } = querySchema.parse({ from: params.get("from") ?? undefined, until: params.get("until") ?? undefined });
    if (until <= from || until.getTime() - from.getTime() > 32 * 86400000) {
      throw new ApiRouteError(400, "INVALID_RANGE", "O período deve ter no máximo 32 dias.");
    }

    const now = new Date();
    const [occurrences, tasks] = await Promise.all([
      prisma.taskOccurrence.findMany({
        where: { userId, scheduledAt: { gte: from, lt: until } },
        include: { task: { select: { id: true, taskCode: true, title: true } } },
        orderBy: { scheduledAt: "asc" },
      }),
      prisma.task.findMany({
        where: { userId, status: "ACTIVE", startDate: { lt: until } },
        include: { _count: { select: { occurrences: true } } },
      }),
    ]);
    const cappedIds = tasks.filter((task) => task.maxOccurrences != null).map((task) => task.id);
    const existingFuture = cappedIds.length ? await prisma.taskOccurrence.findMany({
      where: { userId, taskId: { in: cappedIds }, scheduledAt: { gte: now, lt: until } },
      select: { taskId: true, scheduledAt: true },
    }) : [];
    const existingKeys = new Set(occurrences.map((item) => `${item.taskId}:${item.scheduledAt.toISOString()}`));
    const cappedKeys = new Set(existingFuture.map((item) => `${item.taskId}:${item.scheduledAt.toISOString()}`));
    const projected = tasks.flatMap((task) => {
      if (until <= now) return [];
      const start = task.maxOccurrences == null ? new Date(Math.max(now.getTime(), from.getTime())) : now;
      const dates = buildOccurrenceSchedule(task, start, new Date(until.getTime() - 1));
      let remaining = task.maxOccurrences == null ? Infinity : Math.max(0, task.maxOccurrences - task._count.occurrences);
      return dates.flatMap((date) => {
        const key = `${task.id}:${date.toISOString()}`;
        if (existingKeys.has(key) || cappedKeys.has(key)) return [];
        if (remaining <= 0) return [];
        remaining -= 1;
        if (date < from) return [];
        return [{ id: key, taskId: task.id, taskCode: task.taskCode, title: task.title, scheduledAt: date.toISOString(), status: "PROJECTED" as const }];
      });
    });
    return ok([
      ...occurrences.map((item) => ({ id: item.id, taskId: item.taskId, taskCode: item.task.taskCode, title: item.task.title, scheduledAt: item.scheduledAt.toISOString(), status: item.status })),
      ...projected,
    ].sort ( (a, b) => a.scheduledAt.localeCompare(b.scheduledAt)));
  } catch (error) {
    return handleApiError(error);
  }
}
