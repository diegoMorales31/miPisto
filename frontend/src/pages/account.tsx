import { LogOutIcon } from 'lucide-react'
import { useState, type FormEvent } from 'react'
import { toast } from 'sonner'
import { PageHeader } from '@/components/page-header'
import { RulesCard } from '@/components/rules-card'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { useMe, useSignOutOtherDevices } from '@/hooks/queries'
import { api, signOut } from '@/lib/api'

const MIN_LENGTH = 12

export function AccountPage() {
  const me = useMe()
  const signOutOthers = useSignOutOtherDevices()
  const [current, setCurrent] = useState('')
  const [next, setNext] = useState('')
  const [confirm, setConfirm] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    setError(null)
    if (next.length < MIN_LENGTH) return setError(`The new password needs at least ${MIN_LENGTH} characters.`)
    if (next !== confirm) return setError('The two new passwords do not match.')
    setSaving(true)
    try {
      await api.post('/api/account/password', { currentPassword: current, newPassword: next, confirmPassword: confirm })
      toast.success('Password changed', { description: 'Your other devices are signed out.' })
      setCurrent(''); setNext(''); setConfirm('')
    } catch (err) {
      setError((err as Error).message)
    } finally {
      setSaving(false)
    }
  }

  return (
    <div className="flex max-w-xl flex-col gap-6">
      <PageHeader title="Account" description={me.data ? `Signed in as ${me.data.username}.` : undefined} />

      <Card>
        <CardHeader>
          <CardTitle>Change password</CardTitle>
          <CardDescription>At least {MIN_LENGTH} characters. A short sentence is easy to remember and hard to guess.</CardDescription>
        </CardHeader>
        <CardContent>
          <form onSubmit={(e) => void submit(e)} className="flex flex-col gap-4">
            <div className="flex flex-col gap-1.5">
              <Label htmlFor="current-password">Current password</Label>
              <Input id="current-password" type="password" autoComplete="current-password" required value={current} onChange={(e) => setCurrent(e.target.value)} />
            </div>
            <div className="flex flex-col gap-1.5">
              <Label htmlFor="new-password">New password</Label>
              <Input id="new-password" type="password" autoComplete="new-password" required minLength={MIN_LENGTH} value={next} onChange={(e) => setNext(e.target.value)} />
            </div>
            <div className="flex flex-col gap-1.5">
              <Label htmlFor="confirm-password">Repeat new password</Label>
              <Input id="confirm-password" type="password" autoComplete="new-password" required minLength={MIN_LENGTH} value={confirm} onChange={(e) => setConfirm(e.target.value)} />
            </div>
            {error && <p role="alert" className="text-sm text-destructive">{error}</p>}
            <Button type="submit" disabled={saving} className="self-start">
              {saving ? 'Saving…' : 'Change password'}
            </Button>
          </form>
        </CardContent>
      </Card>

      <Card>
        <CardHeader>
          <CardTitle>Other devices</CardTitle>
          <CardDescription>Lost your phone, or signed in on a computer that is not yours? This device stays signed in.</CardDescription>
        </CardHeader>
        <CardContent>
          <Button variant="outline" disabled={signOutOthers.isPending} onClick={() => signOutOthers.mutate()}>
            {signOutOthers.isPending ? 'Signing out…' : 'Sign out other devices'}
          </Button>
        </CardContent>
      </Card>

      <RulesCard />

      <Button variant="outline" className="self-start" onClick={() => void signOut()}>
        <LogOutIcon data-icon="inline-start" /> Sign out
      </Button>
    </div>
  )
}
