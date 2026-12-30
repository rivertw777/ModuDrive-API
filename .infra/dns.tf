# 첫 apply 뒤 등록 기관의 네임서버를 name_servers 출력값으로 바꿔야 도메인과 SES 인증이 동작한다
resource "aws_route53_zone" "main" {
  count = var.domain_name == null ? 0 : 1

  name = var.domain_name
}
