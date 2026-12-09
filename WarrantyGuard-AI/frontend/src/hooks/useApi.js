import { useCallback, useEffect, useState } from 'react';
import api, { errMsg } from '../services/api';

// Small data-fetching hook: returns { data, loading, error, reload } so every page gets loading + error states for free.
export default function useApi(url, params) {
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const key = JSON.stringify(params || {});

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      setData((await api.get(url, { params: JSON.parse(key) })).data);
    } catch (e) {
      setError(errMsg(e));
    } finally {
      setLoading(false);
    }
  }, [url, key]);

  useEffect(() => { load(); }, [load]);
  return { data, loading, error, reload: load, setData };
}
