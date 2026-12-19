import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { useState } from 'react';
import { expect, it, vi } from 'vitest';
import ConfirmDialog from './ConfirmDialog.jsx';

function Opener(props) {
  const [open, setOpen] = useState(false);
  return (
    <>
      <button type="button" onClick={() => setOpen(true)}>
        Open
      </button>
      {open && (
        <ConfirmDialog title="Sure?" confirmLabel="Do it" onConfirm={() => {}} onCancel={() => setOpen(false)} {...props}>
          <p>It can’t be undone.</p>
        </ConfirmDialog>
      )}
    </>
  );
}

function open(props) {
  render(<Opener {...props} />);
  const opener = screen.getByRole('button', { name: 'Open' });
  opener.focus();
  fireEvent.click(opener);
  return opener;
}

it('starts on Cancel, says what will happen, and gives focus back on Escape', () => {
  const opener = open();
  expect(screen.getByRole('alertdialog', { name: 'Sure?' })).toHaveAccessibleDescription('It can’t be undone.');
  expect(screen.getByRole('button', { name: 'Cancel' })).toHaveFocus();

  fireEvent.keyDown(document, { key: 'Escape' });
  expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
  expect(opener).toHaveFocus();
});

it('keeps Tab inside the dialog', () => {
  open();
  screen.getByRole('button', { name: 'Do it' }).focus();
  fireEvent.keyDown(document, { key: 'Tab' });
  expect(screen.getByRole('button', { name: 'Cancel' })).toHaveFocus();
});

it('stays open and shows why when the action fails', async () => {
  open({ onConfirm: vi.fn().mockRejectedValue(new Error('The draft has started.')) });
  fireEvent.click(screen.getByRole('button', { name: 'Do it' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('The draft has started.');
  expect(screen.getByRole('button', { name: 'Do it' })).toBeEnabled();
});

it('waits for the name to be typed before deleting', async () => {
  const onConfirm = vi.fn();
  open({ onConfirm, typeToConfirm: 'My League' });
  const box = screen.getByLabelText(/Type My League to confirm/);
  expect(box).toHaveFocus();
  expect(screen.getByRole('button', { name: 'Do it' })).toBeDisabled();
  fireEvent.change(box, { target: { value: 'My League' } });
  fireEvent.click(screen.getByRole('button', { name: 'Do it' }));
  await waitFor(() => expect(onConfirm).toHaveBeenCalledWith('My League'));
});
