import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, computed, input, output } from '@angular/core';
import { PassengerAllocation } from '../../../models/reservation.model';

export interface UnifiedTicketView {
  pnrNumber?: string;
  trainNumber: string;
  passengerName: string;
  seatsBooked: number;
  status?: string;
  bookingType?: string;
  coachClass?: string;
  coachNumber?: string;
  berthNumber?: string;
  berthType?: string;
  allocatedBerthsSummary?: string;
  boardingStation?: string;
  destinationStation?: string;
  journeyDate?: string;
  baseFare?: number;
  tatkalSurcharge?: number;
  gstAmount?: number;
  convenienceFee?: number;
  totalFare?: number;
  confirmationProbability?: number;
  waitlistNumber?: number;
  passengers?: PassengerAllocation[];
  recordId?: number;
}

@Component({
  selector: 'app-eticket',
  imports: [CurrencyPipe, DatePipe],
  templateUrl: './eticket.component.html',
  styleUrl: './eticket.component.css',
})
export class EticketComponent {
  readonly ticket = input.required<UnifiedTicketView>();
  readonly closed = output<void>();

  readonly resolvedPassengers = computed<PassengerAllocation[]>(() => {
    const t = this.ticket();
    if (t.passengers && t.passengers.length > 0) {
      return t.passengers;
    }
    return [
      {
        passengerName: t.passengerName,
        age: undefined,
        gender: '--',
        passengerStatus: t.status || 'CONFIRMED',
        coachNumber: t.coachNumber || '--',
        berthNumber: t.berthNumber || '--',
        berthType: t.berthType || 'STD',
      },
    ];
  });

  printTicket(): void {
    const html = this.buildPrintableHtml();
    const iframe = document.createElement('iframe');
    iframe.style.position = 'fixed';
    iframe.style.right = '0';
    iframe.style.bottom = '0';
    iframe.style.width = '0';
    iframe.style.height = '0';
    iframe.style.border = '0';
    iframe.setAttribute('aria-hidden', 'true');
    document.body.appendChild(iframe);

    const doc = iframe.contentDocument || iframe.contentWindow?.document;
    if (!doc || !iframe.contentWindow) {
      document.body.removeChild(iframe);
      window.print();
      return;
    }

    doc.open();
    doc.write(html);
    doc.close();

    const win = iframe.contentWindow;
    const cleanup = () => {
      setTimeout(() => {
        if (iframe.parentNode) {
          iframe.parentNode.removeChild(iframe);
        }
      }, 400);
    };

    win.onafterprint = cleanup;
    setTimeout(() => {
      win.focus();
      win.print();
      cleanup();
    }, 150);
  }

  private buildPrintableHtml(): string {
    const t = this.ticket();
    const passengers = this.resolvedPassengers();
    const fmtInr = (val?: number) =>
      new Intl.NumberFormat('en-IN', {
        style: 'currency',
        currency: 'INR',
        maximumFractionDigits: 0,
      }).format(val ?? 0);

    const fmtDate = (raw?: string) => {
      if (!raw) return 'Scheduled';
      const d = new Date(`${raw}T00:00:00`);
      if (Number.isNaN(d.getTime())) return raw;
      return d.toLocaleDateString('en-IN', { day: '2-digit', month: 'short', year: 'numeric' });
    };

    const rowsHtml = passengers
      .map(
        (p, idx) => `
        <tr>
          <td>${idx + 1}</td>
          <td><strong>${this.escapeHtml(p.passengerName || t.passengerName)}</strong></td>
          <td>${p.age ?? '--'} / ${this.escapeHtml(p.gender || '--')}</td>
          <td><span class="pill">${this.escapeHtml(p.passengerStatus || t.status || 'CONFIRMED')}</span></td>
          <td class="mono">${this.escapeHtml(p.coachNumber || '--')}</td>
          <td class="mono">${this.escapeHtml(p.berthNumber || '--')}</td>
          <td>${this.escapeHtml(p.berthType || 'STD')}</td>
        </tr>`,
      )
      .join('');

    const tatkalRow =
      (t.tatkalSurcharge ?? 0) > 0
        ? `<div><span>Tatkal Surcharge</span><strong>${fmtInr(t.tatkalSurcharge)}</strong></div>`
        : '';

    const statusBadge = `${this.escapeHtml(t.status || 'CONFIRMED')}${t.waitlistNumber ? ` (#${t.waitlistNumber})` : ''}`;

    return `<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <title>SNIRE E-Ticket - ${this.escapeHtml(t.pnrNumber || 'Ticket')}</title>
  <style>
    @page { size: A4; margin: 12mm; }
    * { box-sizing: border-box; }
    body {
      margin: 0;
      padding: 0;
      font-family: 'Inter', -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
      color: #0f172a;
      background: #ffffff;
      font-size: 13px;
      line-height: 1.45;
    }
    .sheet {
      border: 1px solid #cbd5e1;
      border-radius: 10px;
      overflow: hidden;
    }
    .top {
      display: flex;
      justify-content: space-between;
      align-items: center;
      padding: 18px 22px;
      background: #0f172a;
      color: #ffffff;
    }
    .brand h1 { margin: 0; font-size: 18px; letter-spacing: -0.01em; }
    .brand p { margin: 2px 0 0; font-size: 11px; color: #cbd5e1; }
    .pnr { text-align: right; }
    .pnr small { display: block; font-size: 10px; color: #94a3b8; letter-spacing: 0.08em; }
    .pnr strong { display: block; font-size: 18px; font-family: ui-monospace, monospace; margin: 2px 0; }
    .status {
      display: inline-block;
      padding: 2px 8px;
      border-radius: 999px;
      font-size: 10px;
      font-weight: 700;
      background: #ecfdf5;
      color: #047857;
    }
    .grid {
      display: grid;
      grid-template-columns: repeat(4, 1fr);
      gap: 12px;
      padding: 16px 22px;
      background: #f8fafc;
      border-bottom: 1px solid #e2e8f0;
    }
    .grid small { display: block; font-size: 10px; font-weight: 700; color: #64748b; text-transform: uppercase; }
    .grid strong { font-size: 13px; color: #0f172a; }
    .section { padding: 18px 22px; }
    .section h2 {
      margin: 0 0 10px;
      font-size: 12px;
      font-weight: 700;
      text-transform: uppercase;
      letter-spacing: 0.05em;
      color: #475569;
    }
    table { width: 100%; border-collapse: collapse; }
    th {
      text-align: left;
      padding: 8px 10px;
      background: #f1f5f9;
      color: #475569;
      font-size: 11px;
      text-transform: uppercase;
      border-bottom: 1px solid #cbd5e1;
    }
    td {
      padding: 9px 10px;
      border-bottom: 1px solid #e2e8f0;
      font-size: 12.5px;
    }
    tr { page-break-inside: avoid; break-inside: avoid; }
    .mono { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; }
    .pill {
      display: inline-block;
      padding: 2px 7px;
      border-radius: 4px;
      background: #f1f5f9;
      font-size: 11px;
      font-weight: 600;
    }
    .summary {
      margin-top: 12px;
      padding: 9px 12px;
      background: #f8fafc;
      border: 1px solid #e2e8f0;
      border-radius: 6px;
      font-size: 12px;
    }
    .fare {
      display: flex;
      justify-content: space-between;
      align-items: center;
      flex-wrap: wrap;
      gap: 14px;
      padding: 14px 22px;
      background: #f8fafc;
      border-top: 1px solid #e2e8f0;
    }
    .fare span { display: block; font-size: 10.5px; color: #64748b; }
    .fare strong { font-size: 13.5px; }
    .fare .total strong { font-size: 16px; color: #1d4ed8; }
    .foot {
      padding: 12px 22px 16px;
      font-size: 11px;
      color: #64748b;
      border-top: 1px solid #e2e8f0;
    }
  </style>
</head>
<body>
  <div class="sheet">
    <div class="top">
      <div class="brand">
        <h1>SNIRE Electronic Reservation Slip</h1>
        <p>Indian Railway Passenger E-Ticket</p>
      </div>
      <div class="pnr">
        <small>PNR NUMBER</small>
        <strong>${this.escapeHtml(t.pnrNumber || 'N/A')}</strong>
        <span class="status">${statusBadge}</span>
      </div>
    </div>

    <div class="grid">
      <div><small>Train Number</small><strong class="mono">#${this.escapeHtml(t.trainNumber)}</strong></div>
      <div><small>Class &amp; Quota</small><strong>${this.escapeHtml(t.coachClass || 'SL')} &bull; ${this.escapeHtml(t.bookingType || 'GENERAL')}</strong></div>
      <div><small>Boarding At</small><strong>${this.escapeHtml(t.boardingStation || 'Origin')}</strong></div>
      <div><small>Destination</small><strong>${this.escapeHtml(t.destinationStation || 'Destination')}</strong></div>
      <div><small>Journey Date</small><strong>${this.escapeHtml(fmtDate(t.journeyDate))}</strong></div>
      <div><small>Passengers</small><strong>${passengers.length}</strong></div>
      <div><small>Reference ID</small><strong class="mono">#${t.recordId ?? '--'}</strong></div>
      <div><small>Issued On</small><strong>${this.escapeHtml(new Date().toLocaleDateString('en-IN'))}</strong></div>
    </div>

    <div class="section">
      <h2>Passenger &amp; Berth Allocation (${passengers.length})</h2>
      <table>
        <thead>
          <tr>
            <th>#</th>
            <th>Passenger Name</th>
            <th>Age / Gender</th>
            <th>Status</th>
            <th>Coach</th>
            <th>Berth</th>
            <th>Berth Type</th>
          </tr>
        </thead>
        <tbody>${rowsHtml}</tbody>
      </table>
      ${
        t.allocatedBerthsSummary
          ? `<div class="summary"><strong>Berth Allocation:</strong> <span class="mono">${this.escapeHtml(t.allocatedBerthsSummary)}</span></div>`
          : ''
      }
    </div>

    <div class="fare">
      <div><span>Base Fare</span><strong>${fmtInr(t.baseFare)}</strong></div>
      ${tatkalRow}
      <div><span>GST</span><strong>${fmtInr(t.gstAmount)}</strong></div>
      <div><span>Convenience Fee</span><strong>${fmtInr(t.convenienceFee)}</strong></div>
      <div class="total"><span>Total Paid</span><strong>${fmtInr(t.totalFare)}</strong></div>
    </div>

    <div class="foot">
      Carry an original government photo ID (Aadhaar, Passport, PAN, Driving Licence, or Voter ID) during the journey.
    </div>
  </div>
</body>
</html>`;
  }

  private escapeHtml(value: string): string {
    return value
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }
}
