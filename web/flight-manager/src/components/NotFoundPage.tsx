import { Link } from 'react-router';

export default function NotFoundPage() {
  return (
    <section className="placeholder">
      <h1>Not found</h1>
      <p>That page does not exist.</p>
      <p>
        <Link to="/">Go to search</Link>
      </p>
    </section>
  );
}
