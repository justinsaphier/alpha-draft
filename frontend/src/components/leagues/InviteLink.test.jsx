import { fireEvent, screen } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { renderWithRouter } from '../../test/renderWithRouter.jsx';
import InviteLink from './InviteLink.jsx';

const URL = `${window.location.origin}/join/ABCD2345`;

afterEach(() => {
  delete navigator.clipboard;
  delete navigator.share;
});

const set = (name, value) => Object.defineProperty(navigator, name, { value, configurable: true });
const renderLink = () => renderWithRouter(<InviteLink code="ABCD2345" leagueName="Night Owls" />);

it('copies the link and says so', async () => {
  const writeText = vi.fn().mockResolvedValue();
  set('clipboard', { writeText });
  renderLink();
  fireEvent.click(screen.getByRole('button', { name: 'Copy link' }));
  expect(await screen.findByRole('button', { name: 'Copied' })).toBeInTheDocument();
  expect(writeText).toHaveBeenCalledWith(URL);
  expect(screen.queryByRole('button', { name: 'Share' })).not.toBeInTheDocument();
});

it('selects the link when the clipboard is out of reach', async () => {
  renderLink();
  fireEvent.click(screen.getByRole('button', { name: 'Copy link' }));
  expect(await screen.findByText(/The link is selected/)).toBeInTheDocument();
  expect(screen.getByLabelText('Invite link')).toHaveFocus();
});

it('offers the share sheet where there is one', () => {
  const share = vi.fn().mockResolvedValue();
  set('share', share);
  renderLink();
  fireEvent.click(screen.getByRole('button', { name: 'Share' }));
  expect(share).toHaveBeenCalledWith(expect.objectContaining({ url: URL }));
});
