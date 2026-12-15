import { GameWorkspace } from '../../../components/GameWorkspace';

export default async function PlayRoomPage({
  params
}: {
  params: Promise<{ code: string }>;
}) {
  const { code } = await params;
  return <GameWorkspace initialRoomCode={code.toUpperCase()} />;
}
