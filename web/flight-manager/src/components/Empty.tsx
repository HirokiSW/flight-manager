interface EmptyProps {
  message: string;
}

export default function Empty({ message }: EmptyProps) {
  return <p className="empty-state">{message}</p>;
}
