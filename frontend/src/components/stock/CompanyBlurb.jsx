// What the company does. Wikipedia text carries the credit its licence (CC BY-SA) asks for.
function CompanyBlurb({ profile, name }) {
  if (!profile?.blurb) {
    return <p className="company-blurb__none">No description of {name} yet.</p>;
  }
  return (
    <div className="company-blurb">
      <p>{profile.blurb}</p>
      {profile.blurbSourceUrl && (
        <p className="company-blurb__source">
          <a href={profile.blurbSourceUrl} target="_blank" rel="noreferrer">
            From Wikipedia
          </a>{' '}
          ·{' '}
          <a href="https://creativecommons.org/licenses/by-sa/4.0/" target="_blank" rel="noreferrer license">
            {profile.blurbLicense}
          </a>
        </p>
      )}
    </div>
  );
}

export default CompanyBlurb;
