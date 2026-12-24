import type { AdminGroupRecord, AdminUserRecord } from '@app/core/api/admin-api.service';

/** "First Last · email", or the raw id when the profile is unknown. */
export function personLabel(users: AdminUserRecord[], id: string): string {
  const user = users.find((item) => item.id === id);
  return user ? `${user.firstName} ${user.lastName}`.trim() + ` · ${user.email}` : id;
}

export function householdLabel(groups: AdminGroupRecord[], id: string): string {
  return groups.find((item) => item.id === id)?.name ?? id;
}

/** Today as `yyyy-MM-dd` in the local time zone, the format of date inputs. */
export function todayIso(): string {
  const now = new Date();
  const pad = (value: number) => String(value).padStart(2, '0');
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`;
}
