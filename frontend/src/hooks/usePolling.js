import { useCallback, useEffect, useRef, useState } from "react";

export function usePolling(fetcher, intervalMs = 2000) {
  const [data, setData] = useState(null);
  const [error, setError] = useState(null);
  const fetcherRef = useRef(fetcher);
  fetcherRef.current = fetcher;
  const aliveRef = useRef(true);

  const tick = useCallback(async () => {
    try {
      const result = await fetcherRef.current();
      if (aliveRef.current) {
        setData(result);
        setError(null);
      }
    } catch (e) {
      if (aliveRef.current) setError(e.message);
    }
  }, []);

  useEffect(() => {
    aliveRef.current = true;
    tick();
    const timer = setInterval(tick, intervalMs);
    return () => {
      aliveRef.current = false;
      clearInterval(timer);
    };
  }, [tick, intervalMs]);

  return { data, error, refresh: tick };
}