import { useState } from "react";
import { Button } from "./Button";

// Asks once, in place: the action button opens a small box with the real action beside Cancel.
export function Confirm({ title, body, action, trigger, onConfirm }: { title: string; body: string; action: string; trigger?: string; onConfirm: () => void }) {
  const [open, setOpen] = useState(false);
  if (!open) return <Button danger onClick={() => setOpen(true)}>{trigger ?? action}</Button>;
  return (
    <div role="alertdialog" aria-label={title} className="border border-red-300 rounded-lg p-3 my-2 bg-white">
      <p className="font-semibold">{title}</p>
      <p className="text-sm my-1">{body}</p>
      <div className="flex gap-2 flex-wrap">
        <Button danger onClick={() => { setOpen(false); onConfirm(); }}>{action}</Button>
        <Button onClick={() => setOpen(false)}>Cancel</Button>
      </div>
    </div>
  );
}
