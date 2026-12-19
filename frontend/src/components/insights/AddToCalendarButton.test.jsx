import { fireEvent, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { renderWithRouter } from '../../test/renderWithRouter.jsx';
import AddToCalendarButton from './AddToCalendarButton.jsx';

const league = { id: 3, name: 'Test League', status: 'PRESEASON', draftAt: null, firstMonth: '2999-01', seasonMonths: 2 };

describe('AddToCalendarButton', () => {
  let saved;
  beforeEach(() => {
    saved = [];
    URL.createObjectURL = vi.fn((blob) => {
      saved.push(blob);
      return 'blob:calendar';
    });
    URL.revokeObjectURL = vi.fn();
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function click() {
      saved.push(this.download);
    });
  });
  afterEach(() => vi.restoreAllMocks());

  it('downloads the coming dates and says what to do next', async () => {
    renderWithRouter(<AddToCalendarButton league={league} team={{ name: 'Alex United' }} events={['calls']} />);
    fireEvent.click(screen.getByRole('button', { name: 'Add to calendar' }));
    expect(saved[1]).toBe('alpha-draft-test-league.ics');
    expect(saved[0].type).toBe('text/calendar;charset=utf-8');
    expect(await screen.findByText(/2 dates are ready for Alex United/)).toBeInTheDocument();
  });

  it('is not there when no date is left', () => {
    renderWithRouter(<AddToCalendarButton league={{ ...league, status: 'COMPLETE' }} />);
    expect(screen.queryByRole('button')).not.toBeInTheDocument();
  });
});
