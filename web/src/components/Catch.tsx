import { Component, type ReactNode } from 'react'

/** Renders `fallback` when a lazy chunk fails to load or throws, so one failed chunk never blanks the whole page. */
export default class Catch extends Component<{ fallback: ReactNode; onError?: () => void; children: ReactNode }, { failed: boolean }> {
  state = { failed: false }
  static getDerivedStateFromError() {
    return { failed: true }
  }
  componentDidCatch() {
    this.props.onError?.()
  }
  render() {
    return this.state.failed ? this.props.fallback : this.props.children
  }
}
