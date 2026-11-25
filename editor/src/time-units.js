export const displayTime=(seconds,unit)=>+(seconds*(unit==='ticks'?20:1)).toFixed(3);
export const secondsTime=(value,unit)=>Number(value)/(unit==='ticks'?20:1);
export const timeLabel=(seconds,unit)=>displayTime(seconds,unit)+(unit==='ticks'?' tick':' s');
