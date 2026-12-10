import {
  ArrowLeftRight,
  FileClock,
  LayoutGrid,
  ListOrdered,
  type LucideIcon,
  Send,
  UserRound,
  Users,
  Wallet,
} from 'lucide-react';

export interface NavItem {
  to: string;
  label: string;
  icon: LucideIcon;
  /** Match only the exact path (for "/" and "/admin"). */
  end?: boolean;
}

export const customerNav: NavItem[] = [
  { to: '/', label: 'Overview', icon: LayoutGrid, end: true },
  { to: '/accounts', label: 'Accounts', icon: Wallet },
  { to: '/move', label: 'Move money', icon: Send },
  { to: '/transactions', label: 'Transactions', icon: ListOrdered },
  { to: '/profile', label: 'Profile', icon: UserRound },
];

export const adminNav: NavItem[] = [
  { to: '/admin', label: 'Overview', icon: LayoutGrid, end: true },
  { to: '/admin/users', label: 'Users', icon: Users },
  { to: '/admin/accounts', label: 'Accounts', icon: Wallet },
  { to: '/admin/transactions', label: 'Transactions', icon: ArrowLeftRight },
  { to: '/admin/audit', label: 'Audit log', icon: FileClock },
];
