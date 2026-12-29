import { IrisMark } from '../../components/icons';
import { PageHead } from '../../components/ui/PageHead';
import { useSession } from '../session/sessionContext';
import { IrisChat } from './IrisChat';
import './irisPage.css';

/** /portal/paciente/iris: the chat with Iris (DVT-84), under the title of the page. */
export function IrisPage() {
  const { request } = useSession();
  return (
    <div className="page page--narrow iris-page">
      <PageHead title="Iris">
        <IrisMark size={48} />
      </PageHead>
      <IrisChat request={request} />
    </div>
  );
}
