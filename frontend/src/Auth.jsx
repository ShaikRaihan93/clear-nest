import React, { useEffect, useState } from 'react';
import { Home, Leaf, LockKeyhole, ShieldCheck, ArrowLeft, Eye, EyeOff, CheckCircle2 } from 'lucide-react';
import { api } from './api';

export function AuthScreen({ setupRequired, onSignedIn }) {
  const [mode,setMode]=useState(setupRequired?'setup':'login'),[busy,setBusy]=useState(false),[error,setError]=useState(''),[showPassword,setShowPassword]=useState(false);
  const register=mode!=='login';
  return <div className="auth-shell"><aside className="auth-story"><a href="/" className="brand"><span className="brand-mark"><Home size={23}/><Leaf size={12}/></span>ClearNest.</a><div><span className="eyebrow">A LITTLE CLARITY GOES A LONG WAY</span><h1>A calmer today.<br/>A clearer tomorrow.</h1><p>Bring your loans into focus and build a plan for everything that comes after them.</p><ul><li><CheckCircle2 size={19}/>A private workspace for your loans</li><li><CheckCircle2 size={19}/>A finish line you can plan around</li><li><CheckCircle2 size={19}/>Small steps, visible progress</li></ul></div><span className="auth-story-footer"><Leaf size={18}/> A little less debt. A little more life.</span></aside><main className="auth-main"><div className="auth-card"><div className="auth-lock">{mode==='setup'?<ShieldCheck size={26}/>:<LockKeyhole size={25}/>}</div><span className="eyebrow">{mode==='setup'?'FIRST THINGS FIRST':register?'YOUR NEXT CHAPTER':'YOUR HOUSEHOLD, IN FOCUS'}</span><h2>{mode==='setup'?'Set up your admin account.':register?'Make room for your future.':'Welcome back.'}</h2><p>{mode==='setup'?'Create the first administrator using the setup key from your app configuration.':register?'Create your account and start building your plan.':'Sign in to pick up where you left off.'}</p>
    {mode!=='setup'&&<div className="segmented"><button className={mode==='login'?'active':''} onClick={()=>{setMode('login');setError('');}}>Sign in</button><button className={mode==='register'?'active':''} onClick={()=>{setMode('register');setError('');}}>Create account</button></div>}
    <form onSubmit={async e=>{e.preventDefault();setBusy(true);setError('');const input=Object.fromEntries(new FormData(e.currentTarget));if(register && input.password!==input.confirmPassword){setError('The passwords do not match.');setBusy(false);return;}delete input.confirmPassword;try{onSignedIn(await api(`/auth/${mode}`,{method:'POST',body:JSON.stringify(input)}));}catch(err){setError(err.message);}finally{setBusy(false);}}}>
      {mode==='setup'&&<label>One-time setup key<input name="setupToken" type="password" autoComplete="off" required placeholder="APP_SETUP_TOKEN from your .env file"/><small>The key is in household-loan-planner/.env on the machine running the app.</small></label>}
      {register&&<label>Your name<input name="displayName" autoComplete="name" maxLength={100} required placeholder="e.g. Asha Sharma"/></label>}
      <label>Email address<input name="email" type="email" autoComplete="username" maxLength={254} required placeholder="you@example.com"/></label>
      <label>Password<div className="password-field"><input name="password" type={showPassword?'text':'password'} autoComplete={register?'new-password':'current-password'} minLength={register?10:1} maxLength={72} required placeholder={register?'At least 10 characters':'Enter your password'}/><button type="button" className="icon-button" onClick={()=>setShowPassword(!showPassword)} aria-label={showPassword?'Hide password':'Show password'}>{showPassword?<EyeOff size={18}/>:<Eye size={18}/>}</button></div></label>
      {register&&<label>Confirm password<input name="confirmPassword" type={showPassword?'text':'password'} autoComplete="new-password" minLength={10} maxLength={72} required placeholder="Enter your password again"/></label>}
      {error&&<p className="error" role="alert">{error}</p>}<button className="button primary auth-submit" disabled={busy}>{busy?'Please wait…':mode==='setup'?'Create admin account':register?'Create account':'Sign in securely'}</button>
    </form><div className="auth-privacy"><ShieldCheck size={16}/><span>Your loan records are private to your account.</span></div>{mode==='setup'&&<div className="info-note">This setup can be completed once. Regular registration becomes available afterward. Existing loans in this installation will belong to the first admin.</div>}
    </div></main></div>;
}

export function SessionGate({ children }) {
  const [user,setUser]=useState(null),[status,setStatus]=useState(null),[error,setError]=useState('');
  async function load(){setError('');try{const state=await api('/auth/status');setStatus(state);try{setUser(await api('/auth/me'));}catch{setUser(null);}}catch(err){setError(err.message);}}
  useEffect(()=>{load();const expired=()=>{setUser(null);};window.addEventListener('session-expired',expired);return()=>window.removeEventListener('session-expired',expired);},[]);
  if(error)return <div className="auth-loading"><h2>We couldn’t reach ClearNest.</h2><p className="error" role="alert">{error}</p><button className="button primary" onClick={load}>Try again</button></div>;
  if(!status)return <div className="auth-loading"><Leaf size={36}/><p>Opening your private workspace…</p></div>;
  if(!user)return <AuthScreen key={status.setupRequired?'setup':'login'} setupRequired={status.setupRequired} onSignedIn={u=>{setStatus({setupRequired:false});setUser(u);}}/>;
  return children(user,async()=>{await api('/auth/logout',{method:'POST'});setUser(null);});
}
