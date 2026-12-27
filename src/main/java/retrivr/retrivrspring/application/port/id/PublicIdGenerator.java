package retrivr.retrivrspring.application.port.id;

public interface PublicIdGenerator {

  String generateRentalId(Long organizationId);

  String generateLockerRentalId(Long organizationId);

  String generateItemId(Long organizationId);

  String generateCouponCode();
}