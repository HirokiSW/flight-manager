import { useSyncExternalStore } from 'react';
import { isSlowRequestActive, subscribeToSlowRequests } from '../api/client';

export default function SlowRequestNotice() {
  const isSlow = useSyncExternalStore(subscribeToSlowRequests, isSlowRequestActive);

  if (!isSlow) {
    return null;
  }

  return (
    <p className="notice slow-request-notice" role="status">
      The server is waking up. First requests can take up to a minute.
    </p>
  );
}
