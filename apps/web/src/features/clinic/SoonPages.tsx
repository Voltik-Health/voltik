import { CalendarIcon, MessageIcon } from '../../components/icons';
import { PageHead } from '../../components/ui/PageHead';
import { EmptyState } from '../../components/ui/states';
import { useCopy } from '../i18n/useLocale';

// Consultations and messages are made in DVT-89. When they arrive, its <ClinicianAgenda />
// and <Messages side="professional" /> take the place of these two pages.
const pt = {
  visits: 'Consultas',
  visitsAbout: 'As consultas por vídeo que os pacientes marcarem vão aparecer aqui.',
  messages: 'Mensagens',
  messagesAbout: 'As conversas com os pacientes vão aparecer aqui.',
  soon: 'Disponível em breve',
};
const en: typeof pt = {
  visits: 'Appointments',
  visitsAbout: 'The video appointments that patients book will show up here.',
  messages: 'Messages',
  messagesAbout: 'Conversations with patients will show up here.',
  soon: 'Coming soon',
};

export function VisitsPage() {
  const t = useCopy({ pt, en });
  return (
    <div className="page">
      <PageHead title={t.visits} />
      <EmptyState icon={<CalendarIcon />} title={t.soon}>
        {t.visitsAbout}
      </EmptyState>
    </div>
  );
}

export function MessagesPage() {
  const t = useCopy({ pt, en });
  return (
    <div className="page">
      <PageHead title={t.messages} />
      <EmptyState icon={<MessageIcon />} title={t.soon}>
        {t.messagesAbout}
      </EmptyState>
    </div>
  );
}
