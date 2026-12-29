// The alerts, found in the readings with rules close to those of the backend:
// a warning before a low, a critical alert under 55 or over 250.
import type { Alert, AlertPage, AlertType, CarePermission } from '../api/types';
import { HOUR, MINUTE } from '../lib/dates';
import { limitsOf, nameOf, type Db } from './db';
import { ACCOUNTS, joaquim, manuel, type Person } from './people';
import { idOf } from './random';
import { readingsOf, STEP } from './simulator';

type Found = { type: AlertType; at: number; value: number | null };

const TEXTS: Record<AlertType, { severity: Alert['severity']; title: string; message: (value: number | null) => string }> = {
  predicted_low: { severity: 'warning', title: 'Risco de hipoglicemia', message: (v) => `Valor atual: ${v} mg/dL. Pode ficar abaixo do intervalo na próxima meia hora.` },
  predicted_high: { severity: 'warning', title: 'Risco de hiperglicemia', message: (v) => `Valor atual: ${v} mg/dL. Pode ficar acima do intervalo na próxima meia hora.` },
  critical_low: { severity: 'critical', title: 'Glicemia muito baixa', message: (v) => `${v} mg/dL.` },
  critical_high: { severity: 'critical', title: 'Glicemia muito alta', message: (v) => `${v} mg/dL.` },
  sensor_disconnected: { severity: 'warning', title: 'Sensor sem dados', message: () => 'O sensor não envia leituras há mais de 20 minutos.' },
  sensor_expiring: { severity: 'info', title: 'Sensor a expirar', message: () => 'O sensor expira em breve. Tenha um sensor novo à mão.' },
};

function find(db: Db, p: Person, from: number, now: number): Found[] {
  const points = readingsOf(db, p, from, now + 1, now);
  const { target_min_mg_dl: min, critical_low_mg_dl: criticalLow, critical_high_mg_dl: criticalHigh } = limitsOf(db, p.id);
  const found: Found[] = [];
  // After an alert, the next one of that kind needs two hours (or a return to normal).
  const quiet: Partial<Record<AlertType, number>> = {};
  const add = (type: AlertType, at: number, value: number | null) => {
    if (at - (quiet[type] ?? 0) < 2 * HOUR) return;
    quiet[type] = at;
    found.push({ type, at, value });
  };
  points.forEach(({ at, value }, i) => {
    const before = points[i - 1];
    if (before && at - before.at > 20 * MINUTE) add('sensor_disconnected', before.at + 20 * MINUTE, null);
    const soon = points[i + 4];
    if (value >= min && soon && soon.at - at === 4 * STEP && soon.value < min - 4) add('predicted_low', at, value);
    if (value < criticalLow) add('critical_low', at, value);
    if (value > criticalHigh) add('critical_high', at, value);
  });
  return found;
}

/** What the panel asked for, and one warning that is always recent (Joaquim), so there is something to confirm. */
function happening(db: Db, p: Person, now: number): Found | null {
  if (p.id === joaquim.id) return { type: 'predicted_low', at: Math.floor((now - 4 * MINUTE) / HOUR) * HOUR + 4 * MINUTE, value: 84 };
  const { patientId, kind, since, value = 0 } = db.situation;
  if (p.id !== patientId || kind === 'normal') return null;
  if (kind === 'falling') return { type: 'predicted_low', at: since, value: 96 };
  if (kind === 'low') return { type: 'critical_low', at: since, value: 52 };
  if (kind === 'high') return { type: 'critical_high', at: since, value: 266 };
  if (kind === 'silent') return { type: 'sensor_disconnected', at: since, value: null };
  const limits = limitsOf(db, p.id);
  if (value < limits.critical_low_mg_dl) return { type: 'critical_low', at: since, value };
  if (value > limits.critical_high_mg_dl) return { type: 'critical_high', at: since, value };
  return null;
}

export function alertsOf(db: Db, p: Person, from: number, to: number, now = Date.now()): Alert[] {
  const current = happening(db, p, now);
  // The situation of the panel changes the last 40 minutes of readings: its own alert is enough.
  const past = find(db, p, from, now).filter((f) => !current || f.at < current.at - HOUR);
  return [...past, ...(current ? [current] : [])].filter((f) => f.at >= from && f.at < to).map((f) => toAlert(db, p, f, f === current)).sort((a, b) => b.triggered_at.localeCompare(a.triggered_at));
}

/** Who was warned: the person and, unless it is about the sensor, those who already followed them. */
function recipientsOf(db: Db, p: Person, { type, at }: Found): Alert['recipients'] {
  const followers = type.startsWith('sensor') ? [] : db.links.filter((l) => l.patient_id === p.id && l.status === 'active' && Date.parse(l.linked_at!) <= at);
  return [{ user_id: p.userId, full_name: nameOf(db, p) }, ...followers].map(({ user_id, full_name }) => ({
    id: idOf(`recipient ${p.id} ${type} ${at} ${user_id}`), user_id, full_name, channel: 'in_app', delivery_status: 'sent', sent_at: new Date(at).toISOString(),
    delivered_at: null, read_at: null, acknowledged_at: null,
  }));
}

function toAlert(db: Db, p: Person, found: Found, isNew: boolean): Alert {
  const { type, at, value } = found;
  const id = idOf(`alert ${p.id} ${type} ${at}`);
  const { severity, title, message } = TEXTS[type];
  const triggered_at = new Date(at).toISOString();
  const seenAt = new Date(at + 6 * MINUTE).toISOString();
  const by = p.id === manuel.id && severity === 'critical' ? ACCOUNTS.ines : { id: p.userId, full_name: nameOf(db, p) };
  return {
    id, alert_type: type, severity, title, message: message(value), iris_suggested_action: null, triggered_at,
    ...(isNew
      ? { ack_status: 'pending', acknowledged_at: null, acknowledged_by: null, resolution_notes: null }
      : { ack_status: 'acknowledged', acknowledged_at: seenAt, acknowledged_by: { user_id: by.id, full_name: by.full_name }, resolution_notes: null }),
    ...db.alerts[id],
    source_reading_id: null, source_prediction_id: null, device_id: null, source_value_mg_dl: value, recipients: recipientsOf(db, p, found), created_at: triggered_at,
  };
}

/** With 'alerts_only', whoever follows the person sees that something happened, never the value. */
export const asSeenWith = (level: CarePermission) => (alert: Alert): Alert =>
  level === 'alerts_only' ? { ...alert, source_value_mg_dl: null, message: alert.alert_type.startsWith('sensor') ? alert.message : '' } : alert;

/** Applies the filters and the pages of the lists of alerts. */
export function pageOf(alerts: Alert[], search: URLSearchParams): AlertPage {
  const is = (name: string, value: string) => !search.get(name) || search.get(name) === value;
  const kept = alerts.filter((a) => is('ack_status', a.ack_status) && is('severity', a.severity) && is('alert_type', a.alert_type));
  const start = Number(search.get('cursor') ?? 0);
  const limit = Number(search.get('limit') ?? 50);
  return { items: kept.slice(start, start + limit), next_cursor: kept.length > start + limit ? String(start + limit) : null };
}
