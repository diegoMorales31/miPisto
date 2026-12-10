import { Link } from 'react-router'
import { buttonVariants } from '@/components/ui/button'

export function NotFoundPage() {
  return (
    <div className="flex flex-col items-start gap-3 py-16">
      <h1 className="font-heading text-2xl font-semibold">Page not found</h1>
      <p className="text-sm text-muted-foreground">That address does not exist in myXpends.</p>
      <Link to="/" className={buttonVariants()}>Back to the overview</Link>
    </div>
  )
}
