package tech.kayys.numou.businessclosing.domain;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
/** Aggregate root for one business closing interval. */
public final class ClosingPeriod {
 private final ClosingPeriodId id; private final String tenantId; private final String businessReference;
 private final String calendarId; private final int calendarRevision; private final ClosingInterval interval;
 private ClosingPeriodStatus status; private long revision;
 public ClosingPeriod(ClosingPeriodId id,String tenantId,String businessReference,ClosingInterval interval){this(id,tenantId,businessReference,null,0,interval);}
 public ClosingPeriod(ClosingPeriodId id,String tenantId,String businessReference,String calendarId,int calendarRevision,ClosingInterval interval){
  this.id=Objects.requireNonNull(id);this.tenantId=text(tenantId,"tenantId");this.businessReference=text(businessReference,"businessReference");
  if(calendarId==null&&calendarRevision!=0)throw new IllegalArgumentException("calendarRevision requires calendarId");
  if(calendarId!=null&&(calendarId.isBlank()||calendarRevision<1))throw new IllegalArgumentException("calendar identity and positive revision required");
  this.calendarId=calendarId;this.calendarRevision=calendarRevision;this.interval=Objects.requireNonNull(interval);this.status=ClosingPeriodStatus.SCHEDULED;
 }
 public ClosingPeriodOpened open(String actor,String correlation,String causation,Instant at){
  if(status!=ClosingPeriodStatus.SCHEDULED)throw new IllegalStateException("Only a scheduled period can be opened");
  text(actor,"actorReference");text(correlation,"correlationId");text(causation,"causationId");Objects.requireNonNull(at);
  status=ClosingPeriodStatus.OPEN;revision++;return new ClosingPeriodOpened(UUID.randomUUID(),tenantId,businessReference,id,revision,actor,correlation,causation,at,1);
 }
 public ClosingPeriodId id(){return id;} public String tenantId(){return tenantId;} public String businessReference(){return businessReference;}
 public String calendarId(){return calendarId;} public int calendarRevision(){return calendarRevision;} public ClosingInterval interval(){return interval;}
 public ClosingPeriodStatus status(){return status;} public long revision(){return revision;}
 private static String text(String v,String n){if(v==null||v.isBlank())throw new IllegalArgumentException(n+" is required");return v;}
}
