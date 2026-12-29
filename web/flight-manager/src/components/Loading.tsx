interface LoadingProps {
  label?: string;
}

export default function Loading({ label = 'Loading...' }: LoadingProps) {
  return (
    <p className="loading" role="status">
      {label}
    </p>
  );
}
