import { Link } from 'react-router';
import { useAuth } from '../../auth/useAuth.js';
import { paths } from '../../routes/paths.js';
import { useSignOut } from '../../routes/useSignOut.js';
import Icon from './Icon.jsx';
import { usePopover } from './usePopover.js';

// The avatar at the right of the header, with a menu: profile, trophy room, the admin console for
// admins, the theme, and signing out.
function AccountMenu({ theme, onToggleTheme }) {
  const { user, isAdmin } = useAuth();
  const signOut = useSignOut();
  const { isOpen, close, rootRef, buttonProps, panelProps } = usePopover();
  const initial = user.email.charAt(0).toUpperCase();
  const nextTheme = theme === 'dark' ? 'light' : 'dark';

  return (
    <div className="account-menu" ref={rootRef}>
      <button {...buttonProps} className="account-menu__button" aria-label={`Account menu for ${user.email}`}>
        <span className="avatar" aria-hidden="true">
          {initial}
        </span>
        <Icon name="chevronDown" size={14} className="account-menu__chevron" />
      </button>

      {isOpen && (
        <div {...panelProps} className="popover account-menu__panel">
          <div className="account-menu__who">
            <span className="avatar avatar--large" aria-hidden="true">
              {initial}
            </span>
            <span className="account-menu__identity">
              <span className="account-menu__email">{user.email}</span>
              <span className={`role-chip role-chip--${user.role.toLowerCase()}`}>{user.role}</span>
            </span>
          </div>
          <ul className="popover__list">
            <li>
              <Link className="popover__action" to={paths.profile()} onClick={() => close()}>
                <Icon name="user" size={16} /> Profile
              </Link>
            </li>
            <li>
              <Link className="popover__action" to={paths.trophies()} onClick={() => close()}>
                <Icon name="trophy" size={16} /> Trophy room
              </Link>
            </li>
            <li>
              <Link className="popover__action" to={paths.howToPlay()} onClick={() => close()}>
                <Icon name="check" size={16} /> How to play
              </Link>
            </li>
            {isAdmin && (
              <li>
                <Link className="popover__action" to={paths.admin()} onClick={() => close()}>
                  <Icon name="admin" size={16} /> Site admin
                </Link>
              </li>
            )}
            <li>
              <button type="button" className="popover__action" onClick={onToggleTheme}>
                <Icon name="theme" size={16} /> {nextTheme === 'light' ? 'Light theme' : 'Dark theme'}
              </button>
            </li>
          </ul>
          <div className="popover__footer">
            <button type="button" className="popover__action" onClick={signOut}>
              <Icon name="signOut" size={16} /> Sign out
            </button>
          </div>
        </div>
      )}
    </div>
  );
}

export default AccountMenu;
