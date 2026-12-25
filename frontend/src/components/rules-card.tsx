import { Trash2Icon } from 'lucide-react'
import { CategoryDot } from '@/components/category-dot'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { useDeleteRule, useRules } from '@/hooks/queries'

/** "My rules": what MiPisto learned from corrected categories, each with a delete button. */
export function RulesCard() {
  const rules = useRules()
  const remove = useDeleteRule()
  return (
    <Card>
      <CardHeader>
        <CardTitle>My rules</CardTitle>
        <CardDescription>
          Learned when you change a category. Deleting one sorts its transactions again; the ones you chose by hand stay.
        </CardDescription>
      </CardHeader>
      <CardContent>
        {rules.isPending ? (
          <Skeleton className="h-10 w-full" />
        ) : rules.isError ? (
          <p role="alert" className="text-sm text-destructive">{rules.error.message}</p>
        ) : rules.data.length === 0 ? (
          <p className="text-sm text-muted-foreground">No rules yet. Change the category of a transaction to teach one.</p>
        ) : (
          <ul className="divide-y">
            {rules.data.map((rule) => (
              <li key={rule.id} className="flex items-center gap-3 py-2 text-sm">
                <span className="min-w-0 flex-1 break-words">{rule.text}</span>
                <span className="flex shrink-0 items-center gap-1.5 text-muted-foreground">
                  <CategoryDot color={rule.categoryColor} /> {rule.categoryName}
                </span>
                <Button variant="ghost" size="icon" aria-label={`Delete the rule for ${rule.text}`} disabled={remove.isPending} onClick={() => remove.mutate(rule)}>
                  <Trash2Icon />
                </Button>
              </li>
            ))}
          </ul>
        )}
      </CardContent>
    </Card>
  )
}
