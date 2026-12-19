import { act, fireEvent, render, renderHook, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from './ToastProvider.jsx';
import { useToast } from './useToast.js';

// Buttons that raise toasts, as a page would.
function Raiser({ undo }) {
  const toast = useToast();
  return (
    <>
      <button type="button" onClick={() => toast.success('Calls saved.')}>
        Save
      </button>
      <button type="button" onClick={() => toast.error('Could not save your calls.')}>
        Fail
      </button>
      <button type="button" onClick={() => toast.info('Pick saved.', { action: { label: 'Undo', onClick: undo } })}>
        Pick
      </button>
      <button type="button" onClick={() => toast.info(`Note ${Math.random()}`)}>
        Note
      </button>
    </>
  );
}

function renderToasts(props = {}) {
  return render(
    <ToastProvider>
      <Raiser {...props} />
    </ToastProvider>,
  );
}

const click = (name) => fireEvent.click(screen.getByRole('button', { name }));

beforeEach(() => {
  vi.useFakeTimers();
});

afterEach(() => {
  vi.useRealTimers();
});

describe('toasts', () => {
  it('announces a success politely and an error assertively', () => {
    renderToasts();

    click('Save');
    click('Fail');

    expect(screen.getByRole('status')).toHaveTextContent('Calls saved.');
    expect(screen.getByRole('alert')).toHaveTextContent('Could not save your calls.');
  });

  it('closes on its own after a few seconds', () => {
    renderToasts();
    click('Save');

    act(() => {
      vi.advanceTimersByTime(4900);
    });
    expect(screen.getByText('Calls saved.')).toBeInTheDocument();
    act(() => {
      vi.advanceTimersByTime(200);
    });
    expect(screen.queryByText('Calls saved.')).not.toBeInTheDocument();
  });

  it('gives errors longer to read', () => {
    renderToasts();
    click('Fail');

    act(() => {
      vi.advanceTimersByTime(6000);
    });
    expect(screen.getByText('Could not save your calls.')).toBeInTheDocument();
  });

  it('waits while the pointer is on it', () => {
    renderToasts();
    click('Save');
    const toast = screen.getByText('Calls saved.').closest('.toast');

    fireEvent.mouseEnter(toast);
    act(() => {
      vi.advanceTimersByTime(20_000);
    });
    expect(screen.getByText('Calls saved.')).toBeInTheDocument();

    fireEvent.mouseLeave(toast);
    act(() => {
      vi.advanceTimersByTime(5000);
    });
    expect(screen.queryByText('Calls saved.')).not.toBeInTheDocument();
  });

  it('closes with its dismiss button', () => {
    renderToasts();
    click('Save');

    click('Dismiss');

    expect(screen.queryByText('Calls saved.')).not.toBeInTheDocument();
  });

  it('shows the same note once, however often it is raised', () => {
    renderToasts();

    click('Save');
    click('Save');

    expect(screen.getAllByText('Calls saved.')).toHaveLength(1);
  });

  it('keeps at most four on screen, dropping the oldest', () => {
    renderToasts();

    click('Save');
    for (let i = 0; i < 4; i += 1) click('Note');

    expect(screen.queryByText('Calls saved.')).not.toBeInTheDocument();
    expect(screen.getAllByText(/^Note /)).toHaveLength(4);
  });

  it('runs its action and closes', () => {
    const undo = vi.fn();
    renderToasts({ undo });
    click('Pick');

    click('Undo');

    expect(undo).toHaveBeenCalledTimes(1);
    expect(screen.queryByText('Pick saved.')).not.toBeInTheDocument();
  });

  it('cannot be used outside the provider', () => {
    const consoleError = vi.spyOn(console, 'error').mockImplementation(() => {});
    expect(() => renderHook(() => useToast())).toThrow('useToast must be used inside a ToastProvider');
    consoleError.mockRestore();
  });
});
