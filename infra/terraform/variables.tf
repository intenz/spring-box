variable "aws_region" {
  description = "AWS region for Spring Box deployment"
  type        = string
  default     = "eu-north-1"
}

variable "environment" {
  description = "Deployment environment (dev, stage, prod)"
  type        = string
  default     = "dev"

  validation {
    condition     = contains(["dev", "stage", "prod"], var.environment)
    error_message = "environment must be one of: dev, stage, prod."
  }
}

variable "vpc_cidr" {
  description = "CIDR block for the VPC"
  type        = string
  default     = "10.20.0.0/16"
}

variable "db_password" {
  description = "Master password for Amazon RDS PostgreSQL"
  type        = string
  sensitive   = true
}

variable "s3_media_bucket" {
  description = "S3 bucket name for product media"
  type        = string
  default     = "amzn-s3-box-spring"
}

variable "enable_cloudfront" {
  description = "Whether to create a CloudFront distribution (requires AWS account verification)"
  type        = bool
  default     = false
}
