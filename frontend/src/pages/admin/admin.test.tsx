import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { mockApi, page, renderPage } from '../../test/render';
import { AdminAccountsPage } from './AdminAccountsPage';
import { AdminAuditPage } from './AdminAuditPage';

afterEach(() => vi.unstubAllGlobals());

const frozenAccount = {
  accountNumber: '7730901436589',
  type: 'CURRENT',
  currency: 'BDT',
  balance: 43300,
  dailyTransferLimit: 200000,
  status: 'FROZEN',
  ownerId: 7,
  ownerEmail: 'demo.ayesha@example.test',
  createdAt: '2026-12-10T23:05:00Z',
  closedAt: null,
};

it('lists accounts with the URL filters applied to the API query', async () => {
  const calls = mockApi({ '/api/v1/admin/accounts': page([frozenAccount]) });
  renderPage(<AdminAccountsPage />, { url: '/?status=FROZEN' });

  const row = (await screen.findByText('demo.ayesha@example.test')).closest('tr')!;
  expect(within(row).getByText('7730 9014 3658 9')).toBeInTheDocument();
  expect(within(row).getByText('Frozen')).toBeInTheDocument();
  expect(within(row).getByRole('button', { name: 'Unfreeze' })).toBeInTheDocument();
  expect(calls[0]).toBe('/api/v1/admin/accounts?status=FROZEN&page=0&size=25');
});

it('requires a reason before unfreezing', async () => {
  mockApi({ '/api/v1/admin/accounts': page([frozenAccount]) });
  renderPage(<AdminAccountsPage />);
  await userEvent.click(await screen.findByRole('button', { name: 'Unfreeze' }));
  await userEvent.click(screen.getByRole('button', { name: 'Unfreeze account' }));
  expect(screen.getByText('A reason is required')).toBeInTheDocument();
});

it('shows audit entries and expands their details', async () => {
  mockApi({
    '/api/v1/admin/audit-logs': page([
      {
        id: 1,
        occurredAt: '2026-12-10T23:07:00Z',
        actorUserId: 7,
        actorRole: 'CUSTOMER',
        action: 'WITHDRAWAL',
        outcome: 'FAILURE',
        targetType: 'ACCOUNT',
        targetId: '7730901436589',
        clientIp: '127.0.0.1',
        details: { amount: 99999, errorCode: 'INSUFFICIENT_FUNDS' },
      },
    ]),
  });
  renderPage(<AdminAuditPage />);
  const details = await screen.findByRole('button', { name: 'Details' });
  const row = details.closest('tr')!;
  expect(within(row).getByText('Withdrawal')).toBeInTheDocument();
  expect(within(row).getByText('Failed')).toBeInTheDocument();
  expect(within(row).getByText('7730 9014 3658 9')).toBeInTheDocument();
  await userEvent.click(details);
  expect(screen.getByText('৳99,999.00')).toBeInTheDocument();
  expect(screen.getByText('INSUFFICIENT_FUNDS')).toBeInTheDocument();
});
