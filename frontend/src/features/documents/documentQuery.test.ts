import { it, expect } from 'vitest';
import { filenameKey } from './documentQuery';
it.each(['HÓA_ĐƠN-01.PNG', 'Hóa đơn 01.png'.normalize('NFD'), '  hoa   don 01.png '])(
  'finds %s without changing numeric identifiers',
  (name) => {
    expect(filenameKey(name)).toBe('hoa don 01.png');
    expect(filenameKey(name)).not.toContain('don 1.png');
  },
);
