/**
 * Where the Spotyy view goes. Right (the Secondary Side Bar) by default, so the mascot dances just above
 * Spotyy's status bar controls as it does in JetBrains IDEs; left (the Activity Bar) on request, or where
 * VS Code can't take extension views on the right (before 1.106). No vscode import: unit-tested.
 */
export function viewOnLeft(setting: string, version: string): boolean {
  if (setting === 'left') return true;
  const [major, minor] = version.split('.').map(n => parseInt(n, 10));
  if (!Number.isFinite(major) || !Number.isFinite(minor)) return true;
  return !(major > 1 || (major === 1 && minor >= 106));
}
