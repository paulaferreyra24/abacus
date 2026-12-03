import { Pipe, PipeTransform } from '@angular/core';
import { formatAmount, formatSigned } from '../core/money';

/** `{{ '1234.5' | amount }}` → `$1,234.50`; `{{ x | amount: 'signed' }}` adds `+` to credits. */
@Pipe({ name: 'amount' })
export class AmountPipe implements PipeTransform {
  transform(value: string, style: 'plain' | 'signed' = 'plain'): string {
    return style === 'signed' ? formatSigned(value) : formatAmount(value);
  }
}
