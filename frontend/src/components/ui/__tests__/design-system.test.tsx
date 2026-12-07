import { useState } from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, act } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {
  Button,
  ConfirmDialog,
  DataTable,
  Drawer,
  EmptyState,
  Node,
  Pill,
  SearchInput,
  Skeleton,
  SkeletonText,
  StatStrip,
  TiltSurface,
  ToastContainer,
  useToastStore,
  type DataTableColumn,
} from '@/components/ui';

describe('Design System Components', () => {
  beforeEach(() => {
    useToastStore.getState().clear();
  });

  describe('Button', () => {
    it('renders label and handles click', async () => {
      const user = userEvent.setup();
      const onClick = vi.fn();
      render(<Button onClick={onClick}>Approve</Button>);
      const btn = screen.getByRole('button', { name: 'Approve' });
      await user.click(btn);
      expect(onClick).toHaveBeenCalledTimes(1);
    });

    it('disables button and sets aria-busy when isLoading is true', () => {
      render(<Button isLoading>Saving</Button>);
      const btn = screen.getByRole('button', { name: 'Saving' });
      expect(btn).toBeDisabled();
      expect(btn).toHaveAttribute('aria-busy', 'true');
      expect(btn).toHaveClass('disabled:pointer-events-none');
    });

    it('renders magnetic and ripple-enabled primary button cleanly', async () => {
      const user = userEvent.setup();
      const onClick = vi.fn();
      render(
        <Button magnetic ripple onClick={onClick}>
          Launch
        </Button>,
      );
      const btn = screen.getByRole('button', { name: 'Launch' });
      await user.click(btn);
      expect(onClick).toHaveBeenCalledTimes(1);
    });
  });

  describe('TiltSurface', () => {
    it('renders wrapped content inside a perspective transform surface', () => {
      const { container } = render(
        <TiltSurface maxTiltDeg={2.5}>
          <span>Connected Systems</span>
        </TiltSurface>,
      );
      expect(screen.getByText('Connected Systems')).toBeInTheDocument();
      expect(container.firstChild).toHaveStyle({
        transform: 'perspective(960px) rotateX(0deg) rotateY(0deg)',
      });
    });
  });

  describe('Pill', () => {
    it('renders all 6 lifecycle statuses', () => {
      render(
        <div>
          <Pill status="provisioned" />
          <Pill status="pending_approval" />
          <Pill status="auto_revoking" />
          <Pill status="failed" />
          <Pill status="revoked" />
          <Pill status="syncing" />
        </div>,
      );
      expect(screen.getByText('Provisioned')).toBeInTheDocument();
      expect(screen.getByText('Pending Approval')).toBeInTheDocument();
      expect(screen.getByText('Auto-Revoking')).toBeInTheDocument();
      expect(screen.getByText('Failed')).toBeInTheDocument();
      expect(screen.getByText('Revoked')).toBeInTheDocument();
      expect(screen.getByText('Syncing')).toBeInTheDocument();
    });
  });

  describe('StatStrip', () => {
    it('renders metrics with tabular numerals and optional delta', () => {
      render(
        <StatStrip
          items={[
            { label: 'Employees', value: 42, delta: '+3' },
            { label: 'Grant ID', value: 'GR-100', mono: true },
          ]}
        />,
      );
      expect(screen.getByText('Employees')).toBeInTheDocument();
      expect(screen.getByText('42')).toHaveClass('tabular-nums');
      expect(screen.getByText('+3')).toBeInTheDocument();
      expect(screen.getByText('GR-100')).toHaveClass('font-mono');
    });
  });

  describe('DataTable', () => {
    interface Row {
      id: string;
      name: string;
    }
    const columns: Array<DataTableColumn<Row>> = [
      { key: 'id', header: 'ID', mono: true, sortValue: (r) => r.id, render: (r) => r.id },
      { key: 'name', header: 'Name', sortValue: (r) => r.name, render: (r) => r.name },
    ];

    it('sorts rows when sortable column header is clicked', async () => {
      const user = userEvent.setup();
      render(
        <DataTable
          columns={columns}
          data={[
            { id: '2', name: 'Zara' },
            { id: '1', name: 'Alice' },
          ]}
          rowKey={(r) => r.id}
        />,
      );

      const nameSortBtn = screen.getByRole('button', { name: 'Name' });
      await user.click(nameSortBtn);

      const cells = screen.getAllByRole('cell');
      expect(cells[1]).toHaveTextContent('Alice');
      expect(nameSortBtn.closest('th')).toHaveAttribute('aria-sort', 'ascending');

      await user.click(nameSortBtn);
      const cellsDesc = screen.getAllByRole('cell');
      expect(cellsDesc[1]).toHaveTextContent('Zara');
      expect(nameSortBtn.closest('th')).toHaveAttribute('aria-sort', 'descending');
    });

    it('renders EmptyState when data is empty', () => {
      render(
        <DataTable columns={columns} data={[]} rowKey={(r) => r.id} emptyTitle="Nothing here" />,
      );
      expect(screen.getByText('Nothing here')).toBeInTheDocument();
    });

    it('renders loading skeletons when isLoading is true', () => {
      const { container } = render(
        <DataTable columns={columns} data={[]} rowKey={(r) => r.id} isLoading />,
      );
      expect(container.querySelectorAll('.animate-pulse').length).toBeGreaterThan(0);
    });
  });

  describe('Drawer', () => {
    it('renders dialog and closes on Escape key', () => {
      const onClose = vi.fn();
      render(
        <Drawer open onClose={onClose} title="Employee Details">
          <p>Drawer body</p>
        </Drawer>,
      );

      expect(screen.getByRole('dialog', { name: 'Employee Details' })).toBeInTheDocument();
      fireEvent.keyDown(window, { key: 'Escape' });
      expect(onClose).toHaveBeenCalledTimes(1);
    });
  });

  describe('Node', () => {
    it('supports keyboard selection with Enter', () => {
      const onSelect = vi.fn();
      render(
        <Node
          title="GitHub"
          subtitle="core-org"
          status="provisioned"
          onSelect={onSelect}
          meta={[{ label: 'Role', value: 'admin' }]}
        />,
      );

      const node = screen.getByRole('button');
      fireEvent.keyDown(node, { key: 'Enter' });
      expect(onSelect).toHaveBeenCalledTimes(1);
      expect(screen.getByText('admin')).toBeInTheDocument();
    });
  });

  describe('Toast', () => {
    it('displays pushed toast and dismisses on click', async () => {
      const user = userEvent.setup();
      render(<ToastContainer />);

      act(() => {
        useToastStore.getState().push({
          title: 'Policy saved',
          description: 'Rules updated.',
          variant: 'success',
          durationMs: 0,
        });
      });

      expect(await screen.findByText('Policy saved')).toBeInTheDocument();
      await user.click(screen.getByRole('button', { name: 'Dismiss notification' }));
      expect(useToastStore.getState().toasts).toHaveLength(0);
    });
  });

  describe('EmptyState & Skeleton', () => {
    it('renders EmptyState with action', () => {
      render(
        <EmptyState
          title="No policies"
          description="Create your first access policy."
          action={<Button>New Policy</Button>}
        />,
      );
      expect(screen.getByText('No policies')).toBeInTheDocument();
      expect(screen.getByRole('button', { name: 'New Policy' })).toBeInTheDocument();
    });

    it('renders Skeleton and SkeletonText', () => {
      const { container } = render(
        <div>
          <Skeleton className="h-4 w-20" />
          <SkeletonText lines={2} />
        </div>,
      );
      expect(container.querySelectorAll('.animate-pulse')).toHaveLength(3);
    });
  });

  describe('SearchInput', () => {
    it('clears search on clear button click and Escape key', async () => {
      const user = userEvent.setup();
      const onChange = vi.fn();
      render(<SearchInput value="elena" onChange={onChange} />);

      await user.click(screen.getByRole('button', { name: 'Clear search' }));
      expect(onChange).toHaveBeenCalledWith('');

      const input = screen.getByRole('searchbox');
      fireEvent.keyDown(input, { key: 'Escape' });
      expect(onChange).toHaveBeenCalledTimes(2);
    });
  });

  describe('ConfirmDialog', () => {
    it('renders alertdialog and handles confirm and Escape cancel', async () => {
      const user = userEvent.setup();
      const onClose = vi.fn();
      const onConfirm = vi.fn();
      render(
        <ConfirmDialog
          open
          onClose={onClose}
          onConfirm={onConfirm}
          title="Revoke access?"
          description="This cannot be undone."
          confirmLabel="Revoke"
          variant="danger"
        />,
      );

      expect(screen.getByRole('alertdialog', { name: 'Revoke access?' })).toBeInTheDocument();
      await user.click(screen.getByRole('button', { name: 'Revoke' }));
      expect(onConfirm).toHaveBeenCalledTimes(1);

      fireEvent.keyDown(window, { key: 'Escape' });
      expect(onClose).toHaveBeenCalledTimes(1);
    });

    it('restores focus to the triggering element when closed', async () => {
      const user = userEvent.setup();
      const onConfirm = vi.fn();

      function TestHarness() {
        const [open, setOpen] = useState(false);
        return (
          <div>
            <Button onClick={() => setOpen(true)}>Trigger Revoke</Button>
            <ConfirmDialog
              open={open}
              onClose={() => setOpen(false)}
              onConfirm={onConfirm}
              title="Confirm action"
              description="Please confirm."
            />
          </div>
        );
      }

      render(<TestHarness />);
      const trigger = screen.getByRole('button', { name: 'Trigger Revoke' });
      await user.click(trigger);
      expect(screen.getByRole('alertdialog', { name: 'Confirm action' })).toBeInTheDocument();

      await user.click(screen.getByRole('button', { name: 'Cancel' }));
      await vi.waitFor(() => {
        expect(trigger).toHaveFocus();
      });
    });
  });
});
