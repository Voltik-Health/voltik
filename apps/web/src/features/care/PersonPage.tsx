import { useParams } from 'react-router';

import { isMissing } from '../../api/client';
import type { AlertPage, CarePermission, FollowedPatientList, PatientDashboard } from '../../api/types';
import { UsersIcon } from '../../components/icons';
import { Banner } from '../../components/ui/Banner';
import { MissingPage } from '../../components/ui/MissingPage';
import { PageHead } from '../../components/ui/PageHead';
import { Loaded } from '../../components/ui/states';
import { useNow } from '../../lib/useNow';
import { AboutPending } from '../alerts/AboutPending';
import { AlertList } from '../alerts/AlertList';
import { RecordDays } from '../diary/RecordDays';
import { GlucoseChart } from '../glucose/GlucoseChart';
import { lineOf } from '../glucose/series';
import { ReportList } from '../history/ReportList';
import { useCopy } from '../i18n/useLocale';
import { LIVE, together, useGet } from '../portal/data';
import { HOME, PEOPLE } from './paths';
import { PersonContacts } from './PersonContacts';
import { PersonNow } from './PersonNow';
import { StopFollowing } from './StopFollowing';

const pt = {
  person: 'Pessoa acompanhada',
  back: 'Acompanhados',
  can: {
    alerts_only: 'Só recebe alertas desta pessoa.',
    alerts_and_values: 'Pode ver alertas e valores. Não vê o diário completo.',
    full_access: 'Pode ver os valores, os alertas, o diário e os relatórios.',
  } satisfies Record<CarePermission, string>,
  pending: 'Alertas por ver',
  day: 'Últimas 24 horas',
  alerts: 'Alertas recentes',
  dexcom: 'A Voltik não avisa dos valores do sensor',
  dexcomAbout: 'Vêm da Dexcom, cerca de 3 horas depois. Só há alertas das picadas. Combinem quem recebe os alarmes da app da Dexcom.',
  noAlerts: 'Não houve mais alertas nas últimas 24 horas.',
  records: 'Registos das últimas 24 horas',
  missing: 'Não acompanha esta pessoa',
  missingAbout: 'O acesso pode ter terminado. Para voltar, precisa de um novo convite.',
};
const en: typeof pt = {
  person: 'Followed person',
  back: 'Followed',
  can: {
    alerts_only: 'You only get alerts from this person.',
    alerts_and_values: 'You can see alerts and readings. You do not see the full diary.',
    full_access: 'You can see readings, alerts, the diary and reports.',
  },
  pending: 'Unseen alerts',
  day: 'Last 24 hours',
  alerts: 'Recent alerts',
  dexcom: 'Voltik does not alert you about the sensor readings',
  dexcomAbout: 'They come from Dexcom, about 3 hours late. Alerts come only from finger-pricks. Agree who gets the alarms of the Dexcom app.',
  noAlerts: 'There were no more alerts in the last 24 hours.',
  records: 'Logged in the last 24 hours',
  missing: 'You do not follow this person',
  missingAbout: 'The access may have ended. To come back, you need a new invitation.',
};

/**
 * One followed person, like their own home: what needs a look, the value of now,
 * the last hours and, when they share it, the diary and the reports. What the level
 * does not allow comes as `null` from the API, so it is not on the page either.
 */
export function PersonPage() {
  const t = useCopy({ pt, en });
  const now = useNow();
  const { patientId = '' } = useParams();
  const base = `/v1/patients/${patientId}`;
  const day = useGet<PatientDashboard>(`${base}/dashboard`, { every: LIVE });
  // The day brings the alerts of 24 hours. An older one that nobody saw still counts, so it is asked for too.
  const pending = useGet<AlertPage>(`${base}/alerts?ack_status=pending`, { every: LIVE });
  const link = useGet<FollowedPatientList>(PEOPLE).data?.items.find((p) => p.patient_id === patientId);
  const back = { to: HOME, label: t.back };

  if (isMissing(day.error))
    return (
      <MissingPage title={t.missing} back={back} icon={<UsersIcon />}>
        {t.missingAbout}
      </MissingPage>
    );
  return (
    <div className="page">
      <PageHead title={day.data?.full_name ?? link?.full_name ?? t.person} back={back} />
      <Loaded query={together<[PatientDashboard, AlertPage]>(day, pending)} tall>
        {([person, { items: unseen }]) => {
          const { permission_level: level, limits, glucose_series: series, meals, insulin_logs: insulin, activities } = person;
          const seen = person.alerts.filter((alert) => alert.ack_status !== 'pending');
          return (
            <>
              {unseen.length > 0 && (
                <section className="block" aria-labelledby="pending">
                  <h2 id="pending">{t.pending}</h2>
                  <AboutPending alerts={unseen} />
                  <AlertList items={unseen.map((alert) => ({ alert }))} />
                </section>
              )}
              {link?.connected_account === 'dexcom' && (
                <Banner tone="stale" title={t.dexcom}>
                  {t.dexcomAbout}
                </Banner>
              )}
              {limits && <PersonNow person={person} limits={limits} now={now} />}
              {limits && series && (
                <section className="sheet" aria-labelledby="day">
                  <h2 id="day">{t.day}</h2>
                  <GlucoseChart title={t.day} line={lineOf(series, 1)} limits={limits} from={Date.parse(person.from)} to={Date.parse(person.to)} />
                </section>
              )}
              <div className="cols">
                {limits && meals && insulin && activities && (
                  <section className="block" aria-labelledby="records">
                    <h2 id="records">{t.records}</h2>
                    <RecordDays records={{ meals, insulin, activities, readings: [] }} limits={limits} />
                  </section>
                )}
                <section className="block" aria-labelledby="alerts">
                  <h2 id="alerts">{t.alerts}</h2>
                  {seen.length ? <AlertList items={seen.map((alert) => ({ alert }))} /> : <p className="muted">{t.noAlerts}</p>}
                </section>
              </div>
              {level === 'full_access' && (
                <div className="cols">
                  <ReportList path={`${base}/reports`} pages="relatorios/" />
                  <PersonContacts path={`${base}/emergency-contacts`} />
                </div>
              )}
              <footer className="block">
                <p className="muted">{t.can[level]}</p>
                {link && <StopFollowing person={link} />}
              </footer>
            </>
          );
        }}
      </Loaded>
    </div>
  );
}
