import { Link } from 'react-router';

export default function NotAllowedPage() {
  return (
    <section className="placeholder">
      <h1>Not allowed</h1>
      <p>You do not have permission to view this page.</p>
      <p>
        <Link to="/">Go to search</Link>
      </p>
    </section>
  );
}
